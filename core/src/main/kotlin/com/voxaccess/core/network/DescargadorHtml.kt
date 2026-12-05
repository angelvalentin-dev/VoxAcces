package com.voxaccess.core.network

import com.voxaccess.core.compliance.RobotsTxt
import com.voxaccess.core.validator.ResultadoValidacionUrl
import com.voxaccess.core.validator.ValidadorUrl
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

// Resultado sellado de una operación de descarga HTML
sealed class ResultadoDescarga {
    // Representa una descarga HTML completada con éxito
    data class Exito(
        val urlFinal: String,
        val html: String,
        val tiempoMs: Long,
        val tipoContenido: String?
    ) : ResultadoDescarga()

    // Representa un fallo de descarga con mensaje accesible para el usuario
    data class Error(
        val codigoHttp: Int? = null,
        val mensajeAccesible: String,
        val excepcion: Throwable? = null,
        val esCancelada: Boolean = false
    ) : ResultadoDescarga()
}

// Excepción lanzada cuando una redirección apunta a un destino bloqueado
class ExcepcionRedireccionBloqueada(mensaje: String) : IOException(mensaje)

// Excepción lanzada cuando un dominio restringe el acceso en robots.txt
class ExcepcionRobotsBloqueado(mensaje: String) : IOException(mensaje)

// Excepción lanzada cuando el cuerpo descargado supera el tamaño permitido
class ExcepcionLimiteTamanoExcedido(mensaje: String) : IOException(mensaje)

// Valida cada salto de redirección HTTP y reevalúa robots.txt al cambiar dominio
class InterceptorRedireccionesSeguras(
    private val validadorSalto: (String) -> ResultadoValidacionUrl = {
        ValidadorUrl.validarUrlRedireccion(it, exigirHttps = true)
    },
    private val verificadorRobotsEnSalto: ((String) -> Boolean)? = null,
    private val maximoSaltos: Int = MAXIMO_REDIRECCIONES
) : Interceptor {

    companion object {
        // Límite máximo de saltos consecutivos permitidos en una redirección
        const val MAXIMO_REDIRECCIONES = 5

        // Códigos HTTP de redirección inspeccionados por el interceptor
        private val CODIGOS_REDIRECCION = setOf(301, 302, 307, 308)
    }

    // Intercepta solicitudes HTTP siguiendo únicamente redirecciones seguras y permitidas
    override fun intercept(cadena: Interceptor.Chain): Response {
        var solicitudActual = cadena.request()
        var respuesta = cadena.proceed(solicitudActual)
        var saltos = 0

        while (respuesta.code in CODIGOS_REDIRECCION) {
            val destinoCrudo = respuesta.header("Location")?.trim()
            if (destinoCrudo.isNullOrEmpty()) {
                return respuesta
            }

            saltos++
            if (saltos > maximoSaltos) {
                respuesta.close()
                throw ExcepcionRedireccionBloqueada(
                    "Se excedió el máximo de redirecciones permitidas ($maximoSaltos)."
                )
            }

            val urlDestino = try {
                val uriBase = solicitudActual.url.toUri()
                uriBase.resolve(destinoCrudo).toString()
            } catch (_: Exception) {
                respuesta.close()
                throw ExcepcionRedireccionBloqueada(
                    "La redirección apunta a una dirección malformada."
                )
            }

            when (val validacion = validadorSalto(urlDestino)) {
                is ResultadoValidacionUrl.Invalida -> {
                    respuesta.close()
                    throw ExcepcionRedireccionBloqueada(validacion.motivo)
                }
                is ResultadoValidacionUrl.Valida -> {
                    val servidorAnterior = solicitudActual.url.host
                    val uriDestino = URI(validacion.urlNormalizada)
                    val servidorNuevo = uriDestino.host ?: ""

                    // Comprueba robots.txt cuando la redirección cambia de dominio
                    if (!servidorNuevo.equals(servidorAnterior, ignoreCase = true) &&
                        verificadorRobotsEnSalto != null &&
                        !verificadorRobotsEnSalto.invoke(validacion.urlNormalizada)
                    ) {
                        respuesta.close()
                        throw ExcepcionRobotsBloqueado(
                            "El dominio de destino ($servidorNuevo) no permite la lectura automática según su archivo robots.txt."
                        )
                    }

                    respuesta.close()
                    solicitudActual = solicitudActual.newBuilder()
                        .url(validacion.urlNormalizada)
                        .build()
                    respuesta = cadena.proceed(solicitudActual)
                }
            }
        }

        return respuesta
    }
}

// Descarga páginas HTML validando robots.txt, redirecciones seguras y límite de tamaño
class DescargadorHtml(
    clienteBase: OkHttpClient? = null,
    private val verificarRobots: Boolean = true,
    private val validadorSaltoRedireccion: (String) -> ResultadoValidacionUrl = {
        ValidadorUrl.validarUrlRedireccion(it, exigirHttps = true)
    },
    private val maximoBytesHtml: Long = MAXIMO_BYTES_HTML
) {

    companion object {
        // Identificador del agente de usuario enviado en las peticiones HTTP
        const val AGENTE_USUARIO_ACADEMICO =
            "VoxAccess/1.0 (corpus de pruebas academico; Universidad Politecnica de Penjamo)"

        // Tiempo límite total permitido para completar una descarga
        const val TIEMPO_LIMITE_TOTAL_SEGUNDOS = 25L

        // Tamaño máximo permitido para el cuerpo HTML descargado
        const val MAXIMO_BYTES_HTML = 5L * 1024L * 1024L

        // Tamaño máximo permitido al leer un archivo robots.txt
        private const val MAXIMO_BYTES_ROBOTS = 512L * 1024L
    }

    // Memoria caché de archivos robots.txt agrupada por servidor
    private val cacheRobots = ConcurrentHashMap<String, RobotsTxt>()

    // Referencia atómica a la petición activa para permitir su cancelación
    private val llamadaActiva = AtomicReference<Call?>(null)

    // Cliente HTTP dedicado a consultar archivos robots.txt sin redirecciones automáticas
    private val clienteRobots: OkHttpClient = (clienteBase?.newBuilder() ?: OkHttpClient.Builder())
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    // Cliente HTTP principal con verificación de redirecciones y límite de espera
    private val clienteHttp: OkHttpClient = (clienteBase?.newBuilder() ?: OkHttpClient.Builder())
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(TIEMPO_LIMITE_TOTAL_SEGUNDOS, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(
            InterceptorRedireccionesSeguras(
                validadorSalto = validadorSaltoRedireccion,
                verificadorRobotsEnSalto = if (verificarRobots) {
                    { urlDestino -> verificarPermisoRobots(urlDestino) }
                } else {
                    null
                }
            )
        )
        .build()

    // Cancela de inmediato la descarga HTTP en curso si existe
    fun cancelarDescargaActual() {
        llamadaActiva.getAndSet(null)?.cancel()
    }

    // Ejecuta la descarga del documento HTML aplicando todas las reglas de seguridad
    fun descargar(url: String): ResultadoDescarga {
        val uri = try {
            URI(url)
        } catch (excepcion: Exception) {
            return ResultadoDescarga.Error(
                mensajeAccesible = "La dirección web es inválida.",
                excepcion = excepcion
            )
        }

        // Verifica permisos de robots.txt antes de descargar el documento
        if (verificarRobots && !verificarPermisoRobots(url, uri)) {
            return ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = "El sitio web no permite la lectura automática de esta sección según su archivo robots.txt."
            )
        }

        val inicio = System.currentTimeMillis()
        val solicitud = Request.Builder()
            .url(url)
            .header("User-Agent", AGENTE_USUARIO_ACADEMICO)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-MX,es;q=0.9,en-US;q=0.8,en;q=0.7")
            .build()

        val llamada = clienteHttp.newCall(solicitud)
        llamadaActiva.set(llamada)

        // Ejecuta la llamada HTTP y traduce fallos a mensajes accesibles
        return try {
            llamada.execute().use { respuesta ->
                procesarRespuesta(respuesta, inicio)
            }
        } catch (excepcion: ExcepcionRedireccionBloqueada) {
            ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = excepcion.message ?: "Se bloqueó una redirección hacia una dirección no permitida.",
                excepcion = excepcion
            )
        } catch (excepcion: ExcepcionRobotsBloqueado) {
            ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = excepcion.message ?: "El dominio destino restringe la lectura automática en su archivo robots.txt.",
                excepcion = excepcion
            )
        } catch (excepcion: ExcepcionLimiteTamanoExcedido) {
            ResultadoDescarga.Error(
                codigoHttp = 413,
                mensajeAccesible = excepcion.message ?: "La página supera el límite máximo de 5 MB permitido.",
                excepcion = excepcion
            )
        } catch (excepcion: SocketTimeoutException) {
            ResultadoDescarga.Error(
                mensajeAccesible = "La descarga tardó más de 25 segundos y se detuvo. Intenta de nuevo o pega el texto directo.",
                excepcion = excepcion
            )
        } catch (excepcion: IOException) {
            if (llamada.isCanceled()) {
                ResultadoDescarga.Error(
                    mensajeAccesible = "Descarga cancelada por el usuario.",
                    excepcion = excepcion,
                    esCancelada = true
                )
            } else {
                ResultadoDescarga.Error(
                    mensajeAccesible = "No hay conexión a internet o el servidor no respondió. Verifica tu red e inténtalo de nuevo.",
                    excepcion = excepcion
                )
            }
        } catch (excepcion: Exception) {
            ResultadoDescarga.Error(
                mensajeAccesible = "Ocurrió un error inesperado al descargar el artículo: ${excepcion.message}",
                excepcion = excepcion
            )
        } finally {
            llamadaActiva.compareAndSet(llamada, null)
        }
    }

    // Evalúa si la ruta indicada está permitida por el archivo robots.txt del servidor
    private fun verificarPermisoRobots(url: String, uriPrecalculada: URI? = null): Boolean {
        val uri = uriPrecalculada ?: try {
            URI(url)
        } catch (_: Exception) {
            return false
        }
        val claveServidor = "${uri.scheme?.lowercase() ?: "https"}://${uri.host?.lowercase() ?: ""}:${uri.port}"
        val robots = cacheRobots.getOrPut(claveServidor) {
            descargarRobotsTxt(url)
        }
        val ruta = (uri.rawPath?.ifEmpty { "/" } ?: "/") +
            if (uri.rawQuery != null) "?${uri.rawQuery}" else ""
        return robots.esRutaPermitida(ruta, "VoxAccess")
    }

    // Valida el código HTTP, el tamaño del cuerpo y posibles bloqueos automáticos
    private fun procesarRespuesta(respuesta: Response, inicioMs: Long): ResultadoDescarga {
        val codigo = respuesta.code
        val tiempoTotal = System.currentTimeMillis() - inicioMs

        if (!respuesta.isSuccessful) {
            val mensaje = when (codigo) {
                401, 403 -> "El sitio web restringe la descarga automática de este artículo (código $codigo). Puede requerir suscripción o verificación."
                404 -> "La página solicitada no existe o fue retirada (error 404)."
                500, 502, 503, 504 -> "El servidor del sitio web presenta fallas temporales (error $codigo). Intenta más tarde."
                else -> "No fue posible obtener el artículo del servidor (código HTTP $codigo)."
            }
            return ResultadoDescarga.Error(codigoHttp = codigo, mensajeAccesible = mensaje)
        }

        val cuerpo = respuesta.body
            ?: return ResultadoDescarga.Error(
                codigoHttp = codigo,
                mensajeAccesible = "La página web descargada está vacía."
            )

        val longitudContenido = cuerpo.contentLength()
        if (longitudContenido > maximoBytesHtml) {
            return ResultadoDescarga.Error(
                codigoHttp = 413,
                mensajeAccesible = "La página web supera el límite máximo permitido de 5 MB."
            )
        }

        val html = leerCuerpoConLimite(cuerpo.byteStream(), maximoBytesHtml)
        val urlFinal = respuesta.request.url.toString()

        // Detecta páginas de desafío automático de Cloudflare
        if (html.contains("<title>Just a moment...</title>", ignoreCase = true) ||
            html.contains("Attention Required! | Cloudflare", ignoreCase = true)
        ) {
            return ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = "El sitio web solicita verificación anti-bot en el navegador interactivo."
            )
        }

        return ResultadoDescarga.Exito(
            urlFinal = urlFinal,
            html = html,
            tiempoMs = tiempoTotal,
            tipoContenido = respuesta.header("Content-Type")
        )
    }

    // Lee el flujo de entrada deteniéndose si supera el límite de bytes
    private fun leerCuerpoConLimite(flujo: java.io.InputStream, limiteBytes: Long): String {
        val bloqueLectura = ByteArray(8192)
        val salida = ByteArrayOutputStream()
        var totalLeido = 0L

        flujo.use { entrada ->
            while (true) {
                val leidos = entrada.read(bloqueLectura)
                if (leidos == -1) break
                totalLeido += leidos
                if (totalLeido > limiteBytes) {
                    throw ExcepcionLimiteTamanoExcedido(
                        "La página web supera el límite máximo permitido de 5 MB."
                    )
                }
                salida.write(bloqueLectura, 0, leidos)
            }
        }

        return salida.toString(Charsets.UTF_8.name())
    }

    // Descarga y analiza el archivo robots.txt del servidor correspondiente
    private fun descargarRobotsTxt(urlArticulo: String): RobotsTxt {
        return try {
            val urlRobots = RobotsTxt.obtenerUrlRobots(urlArticulo)
            val solicitud = Request.Builder()
                .url(urlRobots)
                .header("User-Agent", AGENTE_USUARIO_ACADEMICO)
                .build()

            clienteRobots.newCall(solicitud).execute().use { respuesta ->
                when {
                    respuesta.isSuccessful && respuesta.body != null -> {
                        val texto = leerCuerpoConLimite(respuesta.body!!.byteStream(), MAXIMO_BYTES_ROBOTS)
                        RobotsTxt.analizar(texto)
                    }
                    // Permite acceso cuando el archivo no existe o hay error cliente
                    respuesta.code in 400..499 -> RobotsTxt.PERMITIR_TODO
                    // Permite acceso temporal si el servidor falla al entregar robots.txt
                    respuesta.code in 500..599 -> RobotsTxt.PERMITIR_TODO
                    else -> RobotsTxt.PERMITIR_TODO
                }
            }
        } catch (_: Exception) {
            RobotsTxt.PERMITIR_TODO
        }
    }
}
