package com.voxaccess.core.extractor

import kotlinx.serialization.json.*
import org.jsoup.nodes.Document

// Almacena los metadatos y texto extraídos desde bloques JSON-LD
data class DatosJsonLd(
    val titulo: String? = null,
    val autor: String? = null,
    val fechaPublicacion: String? = null,
    val idioma: String? = null,
    val cuerpoArticulo: String? = null
)

// Extrae metadatos estructurados y cuerpo de artículos desde JSON-LD
class ExtractorJsonLd(
    private val analizadorJson: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
) {

    // Tipos de esquema reconocidos como artículos periodísticos o informativos
    private val TIPOS_ARTICULO = setOf(
        "newsarticle",
        "article",
        "blogposting",
        "report",
        "techarticle",
        "scholarlyarticle",
        "medicalwebpage"
    )

    // Busca y extrae el bloque JSON-LD más completo del documento
    fun extraer(documento: Document): DatosJsonLd? {
        val bloquesScript = documento.select("script[type=application/ld+json]")
        if (bloquesScript.isEmpty()) return null

        var mejorResultado: DatosJsonLd? = null

        for (bloqueScript in bloquesScript) {
            val contenido = bloqueScript.data().trim()
            if (contenido.isEmpty()) continue

            try {
                val elemento = analizadorJson.parseToJsonElement(contenido)
                val resultado = buscarEnElemento(elemento)
                if (resultado != null) {
                    // Prioriza el bloque que incluye un cuerpo completo de artículo
                    if (resultado.cuerpoArticulo != null && resultado.cuerpoArticulo.length >= 300) {
                        return resultado
                    }
                    if (mejorResultado == null) {
                        mejorResultado = resultado
                    }
                }
            } catch (_: Exception) {
                // Omite bloques JSON-LD con sintaxis inválida
            }
        }

        return mejorResultado
    }

    // Recorre recursivamente objetos y arreglos JSON buscando un artículo
    private fun buscarEnElemento(elemento: JsonElement): DatosJsonLd? {
        return when (elemento) {
            is JsonObject -> procesarObjeto(elemento)
            is JsonArray -> {
                for (elementoLista in elemento) {
                    val resultado = buscarEnElemento(elementoLista)
                    if (resultado?.cuerpoArticulo != null && resultado.cuerpoArticulo.length >= 300) {
                        return resultado
                    }
                }
                null
            }
            else -> null
        }
    }

    // Extrae título, autor, fecha, idioma y cuerpo de un objeto JSON
    private fun procesarObjeto(objeto: JsonObject): DatosJsonLd? {
        // Recorre nodos anidados dentro de la lista de grafo
        if (objeto.containsKey("@graph") && objeto["@graph"] is JsonArray) {
            val arregloGrafo = objeto["@graph"]!!.jsonArray
            for (nodo in arregloGrafo) {
                val resultado = buscarEnElemento(nodo)
                if (resultado != null) return resultado
            }
        }

        val tipo = obtenerTipo(objeto)
        if (tipo == null || !TIPOS_ARTICULO.contains(tipo.lowercase())) {
            return null
        }

        val titulo = objeto["headline"]?.jsonPrimitive?.contentOrNull
            ?: objeto["name"]?.jsonPrimitive?.contentOrNull

        val autor = extraerAutor(objeto["author"])
        val fecha = objeto["datePublished"]?.jsonPrimitive?.contentOrNull
        val idioma = objeto["inLanguage"]?.jsonPrimitive?.contentOrNull
        val cuerpo = objeto["articleBody"]?.jsonPrimitive?.contentOrNull

        return DatosJsonLd(
            titulo = titulo?.trim(),
            autor = autor?.trim(),
            fechaPublicacion = fecha?.trim(),
            idioma = normalizarIdioma(idioma),
            cuerpoArticulo = cuerpo?.trim()
        )
    }

    // Obtiene el tipo semántico declarado en el objeto JSON-LD
    private fun obtenerTipo(objeto: JsonObject): String? {
        val elementoTipo = objeto["@type"] ?: return null
        return when (elementoTipo) {
            is JsonPrimitive -> elementoTipo.contentOrNull
            is JsonArray -> elementoTipo.mapNotNull { it.jsonPrimitive.contentOrNull }.firstOrNull {
                TIPOS_ARTICULO.contains(it.lowercase())
            }
            else -> null
        }
    }

    // Extrae uno o varios nombres de autor desde el nodo indicado
    private fun extraerAutor(elementoAutor: JsonElement?): String? {
        if (elementoAutor == null) return null
        return when (elementoAutor) {
            is JsonPrimitive -> elementoAutor.contentOrNull
            is JsonObject -> elementoAutor["name"]?.jsonPrimitive?.contentOrNull
            is JsonArray -> {
                elementoAutor.mapNotNull { elementoLista ->
                    when (elementoLista) {
                        is JsonPrimitive -> elementoLista.contentOrNull
                        is JsonObject -> elementoLista["name"]?.jsonPrimitive?.contentOrNull
                        else -> null
                    }
                }.joinToString(", ").ifEmpty { null }
            }
            else -> null
        }
    }

    // Normaliza la etiqueta de idioma a un código de dos letras
    private fun normalizarIdioma(textoIdioma: String?): String? {
        if (textoIdioma == null) return null
        val codigo = textoIdioma.trim().lowercase().split("-", "_").firstOrNull() ?: "es"
        return if (codigo.length == 2) codigo else "es"
    }
}
