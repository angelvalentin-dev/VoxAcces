package com.voxaccess.core.repository

import com.voxaccess.core.extractor.ExtractorTresCapas
import com.voxaccess.core.model.ArticuloWeb
import com.voxaccess.core.network.DescargadorHtml
import com.voxaccess.core.network.ResultadoDescarga
import com.voxaccess.core.storage.AlmacenamientoArticulos
import com.voxaccess.core.validator.ResultadoValidacionUrl
import com.voxaccess.core.validator.ValidadorUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Enumera las fases del flujo de obtención y extracción de artículos
enum class EtapaCarga {
    VALIDANDO,
    DESCARGANDO,
    EXTRAYENDO
}

// Señala que el usuario canceló la descarga del artículo en curso
class ExcepcionDescargaCancelada(mensaje: String = "Descarga cancelada.") : Exception(mensaje)

// Coordina validación, descarga, extracción y almacenamiento local de artículos
class RepositorioArticulos(
    private val descargador: DescargadorHtml = DescargadorHtml(),
    private val extractor: ExtractorTresCapas = ExtractorTresCapas(),
    private val almacenamiento: AlmacenamientoArticulos? = null
) {

    // Referencia en memoria al último artículo cargado o restaurado
    private var articuloActivo: ArticuloWeb? = null

    init {
        // Restaura el último artículo guardado al inicializar el repositorio
        articuloActivo = almacenamiento?.obtenerUltimo()
    }

    // Devuelve el artículo actualmente activo en memoria
    fun obtenerArticuloActivo(): ArticuloWeb? = articuloActivo

    // Establece el artículo activo y lo guarda en almacenamiento local
    fun fijarArticuloActivo(articulo: ArticuloWeb) {
        this.articuloActivo = articulo
        almacenamiento?.guardar(articulo)
    }

    // Solicita al descargador cancelar la transferencia activa
    fun cancelarDescargaActual() {
        descargador.cancelarDescargaActual()
    }

    // Valida el enlace, descarga el HTML, extrae el artículo y lo persiste
    suspend fun procesarYGuardar(
        urlOTexto: String,
        alCambiarEtapa: ((EtapaCarga) -> Unit)? = null
    ): Result<ArticuloWeb> = withContext(Dispatchers.IO) {
        ensureActive()
        alCambiarEtapa?.invoke(EtapaCarga.VALIDANDO)

        // Valida y normaliza la dirección web ingresada
        val validacion = ValidadorUrl.extraerYValidar(urlOTexto)
        val urlValida = when (validacion) {
            is ResultadoValidacionUrl.Valida -> validacion.urlNormalizada
            is ResultadoValidacionUrl.Invalida -> return@withContext Result.failure(
                IllegalArgumentException(validacion.motivo)
            )
        }

        ensureActive()
        alCambiarEtapa?.invoke(EtapaCarga.DESCARGANDO)

        // Descarga el documento HTML cumpliendo robots.txt y límites de seguridad
        val resultadoDescarga = descargador.descargar(urlValida)
        val (urlFinal, html, tiempoDescarga) = when (resultadoDescarga) {
            is ResultadoDescarga.Exito -> Triple(
                resultadoDescarga.urlFinal,
                resultadoDescarga.html,
                resultadoDescarga.tiempoMs
            )
            is ResultadoDescarga.Error -> {
                if (resultadoDescarga.esCancelada) {
                    return@withContext Result.failure(
                        ExcepcionDescargaCancelada(resultadoDescarga.mensajeAccesible)
                    )
                }
                return@withContext Result.failure(
                    IllegalStateException(resultadoDescarga.mensajeAccesible, resultadoDescarga.excepcion)
                )
            }
        }

        ensureActive()
        alCambiarEtapa?.invoke(EtapaCarga.EXTRAYENDO)

        // Extrae el contenido principal por capas y guarda el resultado
        return@withContext try {
            val articulo = extractor.extraerArticulo(
                html = html,
                urlOriginal = urlFinal,
                tiempoDescargaMs = tiempoDescarga
            )

            // Persiste el artículo procesado y su HTML original en disco
            almacenamiento?.guardar(articulo, html)
            articuloActivo = articulo

            Result.success(articulo)
        } catch (excepcion: CancellationException) {
            throw excepcion
        } catch (excepcion: Exception) {
            Result.failure(excepcion)
        }
    }

    // Procesa texto pegado directamente y lo guarda como artículo activo
    suspend fun procesarTextoDirecto(
        texto: String,
        tituloOpcional: String? = null
    ): Result<ArticuloWeb> = withContext(Dispatchers.IO) {
        return@withContext try {
            val articulo = extractor.extraerDesdeTextoDirecto(
                texto = texto,
                tituloOpcional = tituloOpcional
            )
            almacenamiento?.guardar(articulo)
            articuloActivo = articulo
            Result.success(articulo)
        } catch (excepcion: Exception) {
            Result.failure(excepcion)
        }
    }

    // Devuelve todos los artículos almacenados localmente
    fun listarArticulosGuardados(): List<ArticuloWeb> {
        return almacenamiento?.listarTodos() ?: emptyList()
    }

    // Elimina el artículo activo y limpia el almacenamiento local
    fun eliminarTodosLosArticulos(): Int {
        articuloActivo = null
        return almacenamiento?.eliminarTodos() ?: 0
    }
}
