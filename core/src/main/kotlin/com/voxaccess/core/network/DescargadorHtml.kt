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

sealed class ResultadoDescarga {
    data class Exito(
        val urlFinal: String,
        val html: String,
        val tiempoMs: Long,
        val contentType: String?
    ) : ResultadoDescarga()

    data class Error(
        val codigoHttp: Int? = null,
        val mensajeAccesible: String,
        val excepcion: Throwable? = null,
        val esCancelada: Boolean = false
    ) : ResultadoDescarga()
}

class RedireccionBloqueadaException(mensaje: String) : IOException(mensaje)
class RobotsBloqueadoException(mensaje: String) : IOException(mensaje)
class LimiteTamanoExcedidoException(mensaje: String) : IOException(mensaje)

/**
 * Interceptor de OkHttp que inspecciona cada salto en redirecciones 301, 302, 307 y 308,
 * valida que el destino sea seguro (bloqueando IPv4 privadas e IPv6 locales) y
 * vuelve a comprobar robots.txt cuando cambia de dominio.
 */
class InterceptorRedireccionesSeguras(
    private val validadorSalto: (String) -> ResultadoValidacionUrl = {
        ValidadorUrl.validarUrlRedireccion(it, exigirHttps = true)
    },
    private val verificadorRobotsEnSalto: ((String) -> Boolean)? = null,
    private val maxSaltos: Int = MAX_REDIRECCIONES
) : Interceptor {

    companion object {
        const val MAX_REDIRECCIONES = 5
        private val CODIGOS_REDIRECCION = setOf(301, 302, 307, 308)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        var solicitudActual = chain.request()
        var respuesta = chain.proceed(solicitudActual)
        var saltos = 0

        while (respuesta.code in CODIGOS_REDIRECCION) {
            val destinoCrudo = respuesta.header("Location")?.trim()
            if (destinoCrudo.isNullOrEmpty()) {
                return respuesta
            }

            saltos++
            if (saltos > maxSaltos) {
                respuesta.close()
                throw RedireccionBloqueadaException(
                    "Se excedió el máximo de redirecciones permitidas ($maxSaltos)."
                )
            }

            val urlDestino = try {
                val baseUri = solicitudActual.url.toUri()
                baseUri.resolve(destinoCrudo).toString()
            } catch (e: Exception) {
                respuesta.close()
                throw RedireccionBloqueadaException(
                    "La redirección apunta a una dirección malformada."
                )
            }

            when (val validacion = validadorSalto(urlDestino)) {
                is ResultadoValidacionUrl.Invalida -> {
                    respuesta.close()
                    throw RedireccionBloqueadaException(validacion.motivo)
                }
                is ResultadoValidacionUrl.Valida -> {
                    val hostAnterior = solicitudActual.url.host
                    val uriDestino = URI(validacion.urlNormalizada)
                    val hostNuevo = uriDestino.host ?: ""

                    // Si la redirección cambia de dominio, re-evaluar robots.txt del nuevo host
                    if (!hostNuevo.equals(hostAnterior, ignoreCase = true) &&
                        verificadorRobotsEnSalto != null &&
                        !verificadorRobotsEnSalto.invoke(validacion.urlNormalizada)
                    ) {
                        respuesta.close()
                        throw RobotsBloqueadoException(
                            "El dominio de destino ($hostNuevo) no permite la lectura automática según su archivo robots.txt."
                        )
                    }

                    respuesta.close()
                    solicitudActual = solicitudActual.newBuilder()
                        .url(validacion.urlNormalizada)
                        .build()
                    respuesta = chain.proceed(solicitudActual)
                }
            }
        }

        return respuesta
    }
}

class DescargadorHtml(
    clientBase: OkHttpClient? = null,
    private val verificarRobots: Boolean = true,
    private val validadorSaltoRedireccion: (String) -> ResultadoValidacionUrl = {
        ValidadorUrl.validarUrlRedireccion(it, exigirHttps = true)
    },
    private val maxBytesHtml: Long = MAX_BYTES_HTML
) {

    companion object {
        const val USER_AGENT_ACADEMICO =
            "VoxAccess/1.0 (corpus de pruebas academico; Universidad Politecnica de Penjamo)"
        const val TIMEOUT_TOTAL_SEGUNDOS = 25L
        const val MAX_BYTES_HTML = 5L * 1024L * 1024L // 5 MB
        private const val MAX_BYTES_ROBOTS = 512L * 1024L // 512 KB
    }

    private val cacheRobots = ConcurrentHashMap<String, RobotsTxt>()
    private val llamadaActiva = AtomicReference<Call?>(null)

    private val clientRobots: OkHttpClient = (clientBase?.newBuilder() ?: OkHttpClient.Builder())
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val client: OkHttpClient = (clientBase?.newBuilder() ?: OkHttpClient.Builder())
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(TIMEOUT_TOTAL_SEGUNDOS, TimeUnit.SECONDS)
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

    /**
     * Cancela la descarga HTTP en curso, si existe.
     */
    fun cancelarDescargaActual() {
        llamadaActiva.getAndSet(null)?.cancel()
    }

    fun descargar(url: String): ResultadoDescarga {
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return ResultadoDescarga.Error(
                mensajeAccesible = "La dirección web es inválida.",
                excepcion = e
            )
        }

        // Verificar robots.txt antes de descargar
        if (verificarRobots && !verificarPermisoRobots(url, uri)) {
            return ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = "El sitio web no permite la lectura automática de esta sección según su archivo robots.txt."
            )
        }

        val inicio = System.currentTimeMillis()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT_ACADEMICO)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-MX,es;q=0.9,en-US;q=0.8,en;q=0.7")
            .build()

        val call = client.newCall(request)
        llamadaActiva.set(call)

        return try {
            call.execute().use { response ->
                procesarRespuesta(response, inicio)
            }
        } catch (e: RedireccionBloqueadaException) {
            ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = e.message ?: "Se bloqueó una redirección hacia una dirección no permitida.",
                excepcion = e
            )
        } catch (e: RobotsBloqueadoException) {
            ResultadoDescarga.Error(
                codigoHttp = 403,
                mensajeAccesible = e.message ?: "El dominio destino restringe la lectura automática en su archivo robots.txt.",
                excepcion = e
            )
        } catch (e: LimiteTamanoExcedidoException) {
            ResultadoDescarga.Error(
                codigoHttp = 413,
                mensajeAccesible = e.message ?: "La página supera el límite máximo de 5 MB permitido.",
                excepcion = e
            )
        } catch (e: SocketTimeoutException) {
            ResultadoDescarga.Error(
                mensajeAccesible = "La descarga tardó más de 25 segundos y se detuvo. Intenta de nuevo o pega el texto directo.",
                excepcion = e
            )
        } catch (e: IOException) {
            if (call.isCanceled()) {
                ResultadoDescarga.Error(
                    mensajeAccesible = "Descarga cancelada por el usuario.",
                    excepcion = e,
                    esCancelada = true
                )
            } else {
                ResultadoDescarga.Error(
                    mensajeAccesible = "No hay conexión a internet o el servidor no respondió. Verifica tu red e inténtalo de nuevo.",
                    excepcion = e
                )
            }
        } catch (e: Exception) {
            ResultadoDescarga.Error(
                mensajeAccesible = "Ocurrió un error inesperado al descargar el artículo: ${e.message}",
                excepcion = e
            )
        } finally {
            llamadaActiva.compareAndSet(call, null)
        }
    }

    private fun verificarPermisoRobots(url: String, uriPrecalculada: URI? = null): Boolean {
        val uri = uriPrecalculada ?: try {
            URI(url)
        } catch (_: Exception) {
            return false
        }
        val claveHost = "${uri.scheme?.lowercase() ?: "https"}://${uri.host?.lowercase() ?: ""}:${uri.port}"
        val robots = cacheRobots.getOrPut(claveHost) {
            descargarRobotsTxt(url)
        }
        val ruta = (uri.rawPath?.ifEmpty { "/" } ?: "/") +
            if (uri.rawQuery != null) "?${uri.rawQuery}" else ""
        return robots.esRutaPermitida(ruta, "VoxAccess")
    }

    private fun procesarRespuesta(response: Response, inicioMs: Long): ResultadoDescarga {
        val codigo = response.code
        val tiempoTotal = System.currentTimeMillis() - inicioMs

        if (!response.isSuccessful) {
            val mensaje = when (codigo) {
                401, 403 -> "El sitio web restringe la descarga automática de este artículo (código $codigo). Puede requerir suscripción o verificación."
                404 -> "La página solicitada no existe o fue retirada (error 404)."
                500, 502, 503, 504 -> "El servidor del sitio web presenta fallas temporales (error $codigo). Intenta más tarde."
                else -> "No fue posible obtener el artículo del servidor (código HTTP $codigo)."
            }
            return ResultadoDescarga.Error(codigoHttp = codigo, mensajeAccesible = mensaje)
        }

        val body = response.body
            ?: return ResultadoDescarga.Error(
                codigoHttp = codigo,
                mensajeAccesible = "La página web descargada está vacía."
            )

        val contentLength = body.contentLength()
        if (contentLength > maxBytesHtml) {
            return ResultadoDescarga.Error(
                codigoHttp = 413,
                mensajeAccesible = "La página web supera el límite máximo permitido de 5 MB."
            )
        }

        val html = leerCuerpoConLimite(body.byteStream(), maxBytesHtml)
        val urlFinal = response.request.url.toString()

        // Detectar verificación anti-bot de Cloudflare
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
            contentType = response.header("Content-Type")
        )
    }

    private fun leerCuerpoConLimite(stream: java.io.InputStream, limiteBytes: Long): String {
        val buffer = ByteArray(8192)
        val salida = ByteArrayOutputStream()
        var totalLeido = 0L

        stream.use { entrada ->
            while (true) {
                val leidos = entrada.read(buffer)
                if (leidos == -1) break
                totalLeido += leidos
                if (totalLeido > limiteBytes) {
                    throw LimiteTamanoExcedidoException(
                        "La página web supera el límite máximo permitido de 5 MB."
                    )
                }
                salida.write(buffer, 0, leidos)
            }
        }

        return salida.toString(Charsets.UTF_8.name())
    }

    private fun descargarRobotsTxt(urlArticulo: String): RobotsTxt {
        return try {
            val urlRobots = RobotsTxt.obtenerUrlRobots(urlArticulo)
            val req = Request.Builder()
                .url(urlRobots)
                .header("User-Agent", USER_AGENT_ACADEMICO)
                .build()

            clientRobots.newCall(req).execute().use { res ->
                when {
                    res.isSuccessful && res.body != null -> {
                        val texto = leerCuerpoConLimite(res.body!!.byteStream(), MAX_BYTES_ROBOTS)
                        RobotsTxt.parsear(texto)
                    }
                    // RFC 9309: 404 (y 4xx) implica permitir acceso por ausencia de restricciones
                    res.code in 400..499 -> RobotsTxt.PERMITIR_TODO
                    // 5xx: falla temporal del servidor; se maneja sin bloquear ni lanzar excepción
                    res.code in 500..599 -> RobotsTxt.PERMITIR_TODO
                    else -> RobotsTxt.PERMITIR_TODO
                }
            }
        } catch (_: Exception) {
            RobotsTxt.PERMITIR_TODO
        }
    }
}
