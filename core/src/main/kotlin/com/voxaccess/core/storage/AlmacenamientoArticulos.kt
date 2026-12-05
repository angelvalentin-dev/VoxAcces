package com.voxaccess.core.storage

import com.voxaccess.core.model.ArticuloWeb
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

// Gestiona la persistencia local de artículos procesados y su HTML original
class AlmacenamientoArticulos(
    directorioBase: File,
    private val serializadorJson: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
) {

    // Directorios y archivo de índice usados para almacenar artículos localmente
    private val carpetaArticulos = File(directorioBase, "articulos_json").apply { mkdirs() }
    private val carpetaHtml = File(directorioBase, "articulos_html").apply { mkdirs() }
    private val archivoUltimoId = File(directorioBase, "ultimo_articulo_id.txt")

    // Guarda el artículo en formato JSON y opcionalmente su HTML original
    @Synchronized
    fun guardar(articulo: ArticuloWeb, htmlOriginal: String? = null) {
        val archivoJson = File(carpetaArticulos, "${articulo.id}.json")
        archivoJson.writeText(serializadorJson.encodeToString(articulo), Charsets.UTF_8)

        if (!htmlOriginal.isNullOrEmpty()) {
            val archivoHtml = File(carpetaHtml, "${articulo.id}.html")
            archivoHtml.writeText(htmlOriginal, Charsets.UTF_8)
        }

        archivoUltimoId.writeText(articulo.id, Charsets.UTF_8)
    }

    // Recupera el último artículo guardado en el almacenamiento local
    @Synchronized
    fun obtenerUltimo(): ArticuloWeb? {
        if (!archivoUltimoId.exists()) return null
        val id = archivoUltimoId.readText().trim()
        if (id.isEmpty()) return null
        return obtenerPorId(id)
    }

    // Carga y deserializa un artículo guardado mediante su identificador
    @Synchronized
    fun obtenerPorId(id: String): ArticuloWeb? {
        val archivo = File(carpetaArticulos, "$id.json")
        if (!archivo.exists()) return null
        return try {
            serializadorJson.decodeFromString<ArticuloWeb>(archivo.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    // Recupera el documento HTML original asociado al identificador dado
    @Synchronized
    fun obtenerHtmlOriginal(id: String): String? {
        val archivo = File(carpetaHtml, "$id.html")
        if (!archivo.exists()) return null
        return archivo.readText(Charsets.UTF_8)
    }

    // Lista todos los artículos guardados ordenados del más reciente al más antiguo
    @Synchronized
    fun listarTodos(): List<ArticuloWeb> {
        val archivos = carpetaArticulos.listFiles { archivo -> archivo.extension == "json" } ?: return emptyList()
        return archivos.mapNotNull { archivo ->
            try {
                serializadorJson.decodeFromString<ArticuloWeb>(archivo.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.fechaGuardadoMs }
    }

    // Elimina un artículo guardado y su respaldo HTML si existe
    @Synchronized
    fun eliminar(id: String): Boolean {
        val archivoJson = File(carpetaArticulos, "$id.json")
        val archivoHtml = File(carpetaHtml, "$id.html")
        val eliminado = archivoJson.delete()
        archivoHtml.delete()
        if (archivoUltimoId.exists() && archivoUltimoId.readText().trim() == id) {
            archivoUltimoId.delete()
        }
        return eliminado
    }

    // Borra todos los artículos guardados y devuelve la cantidad eliminada
    @Synchronized
    fun eliminarTodos(): Int {
        var eliminados = 0
        carpetaArticulos.listFiles()?.forEach { archivo ->
            if (archivo.delete()) eliminados++
        }
        carpetaHtml.listFiles()?.forEach { archivo ->
            archivo.delete()
        }
        if (archivoUltimoId.exists()) {
            archivoUltimoId.delete()
        }
        return eliminados
    }
}
