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

enum class EtapaCarga {
    VALIDANDO,
    DESCARGANDO,
    EXTRAYENDO
}

class DescargaCanceladaException(mensaje: String = "Descarga cancelada.") : Exception(mensaje)

class RepositorioArticulos(
    private val descargador: DescargadorHtml = DescargadorHtml(),
    private val extractor: ExtractorTresCapas = ExtractorTresCapas(),
    private val almacenamiento: AlmacenamientoArticulos? = null
) {

    private var articuloActivo: ArticuloWeb? = null

    init {
        // Recuperar el último artículo guardado
        articuloActivo = almacenamiento?.obtenerUltimo()
    }

    fun obtenerArticuloActivo(): ArticuloWeb? = articuloActivo

    fun fijarArticuloActivo(articulo: ArticuloWeb) {
        this.articuloActivo = articulo
        almacenamiento?.guardar(articulo)
    }

    fun cancelarDescargaActual() {
        descargador.cancelarDescargaActual()
    }

    suspend fun procesarYGuardar(
        urlOTexto: String,
        alCambiarEtapa: ((EtapaCarga) -> Unit)? = null
    ): Result<ArticuloWeb> = withContext(Dispatchers.IO) {
        ensureActive()
        alCambiarEtapa?.invoke(EtapaCarga.VALIDANDO)

        // Validar y normalizar la URL
        val validacion = ValidadorUrl.extraerYValidar(urlOTexto)
        val urlValida = when (validacion) {
            is ResultadoValidacionUrl.Valida -> validacion.urlNormalizada
            is ResultadoValidacionUrl.Invalida -> return@withContext Result.failure(
                IllegalArgumentException(validacion.motivo)
            )
        }

        ensureActive()
        alCambiarEtapa?.invoke(EtapaCarga.DESCARGANDO)

        // Descargar el HTML respetando robots.txt y límites de seguridad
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
                        DescargaCanceladaException(resultadoDescarga.mensajeAccesible)
                    )
                }
                return@withContext Result.failure(
                    IllegalStateException(resultadoDescarga.mensajeAccesible, resultadoDescarga.excepcion)
                )
            }
        }

        ensureActive()
        alCambiarEtapa?.invoke(EtapaCarga.EXTRAYENDO)

        // Extraer el contenido por capas
        return@withContext try {
            val articulo = extractor.extraerArticulo(
                html = html,
                urlOriginal = urlFinal,
                tiempoDescargaMs = tiempoDescarga
            )

            // Guardar en el almacenamiento local
            almacenamiento?.guardar(articulo, html)
            articuloActivo = articulo

            Result.success(articulo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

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
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listarArticulosGuardados(): List<ArticuloWeb> {
        return almacenamiento?.listarTodos() ?: emptyList()
    }

    fun eliminarTodosLosArticulos(): Int {
        articuloActivo = null
        return almacenamiento?.eliminarTodos() ?: 0
    }
}
