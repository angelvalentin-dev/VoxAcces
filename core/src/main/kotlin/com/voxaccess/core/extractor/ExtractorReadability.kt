package com.voxaccess.core.extractor

import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

// Almacena el título, los párrafos estructurados y el texto plano extraído
data class ContenidoExtraido(
    val titulo: String,
    val subtitulosYParrafos: List<ParrafoArticulo>,
    val textoPlano: String
)

// Representa un bloque textual del artículo indicando su rol semántico
data class ParrafoArticulo(
    val texto: String,
    val esEncabezado: Boolean = false,
    val esTabla: Boolean = false
)

// Extrae el contenido principal de un documento HTML eliminando ruido visual
class ExtractorReadability {

    companion object {
        // Expresiones regulares para depurar referencias numéricas y espacios sobrantes
        private val EXPRESION_REFERENCIAS = Regex("\\[\\d+\\]")
        private val EXPRESION_EDITAR = Regex("\\[editar\\]", RegexOption.IGNORE_CASE)
        private val EXPRESION_ESPACIOS = Regex("\\s+")

        // Selectores de elementos ajenos al artículo principal que se descartan
        private val SELECTORES_RUIDO = listOf(
            "script", "style", "noscript", "sup.reference",
            "nav", "header:not(article header):not(main header)", "footer", "aside", "form", "iframe",
            ".cookie", ".cookies", "#cookie-banner", ".ad", ".ads",
            ".advertisement", ".banner-ad", ".social-share", ".share-buttons",
            ".mw-editsection", ".reference", ".reflist", ".navbox",
            ".sidebar", ".comments", "#comments", ".related-posts",
            ".te-recomendamos", ".en-xataka"
        )

        // Selector combinado para eliminar elementos de ruido en una pasada
        private val SELECTOR_RUIDO_UNIFICADO: String = SELECTORES_RUIDO.joinToString(", ")

        // Etiquetas semánticas cuyo texto conforma el cuerpo del artículo
        private const val SELECTOR_NODOS_CONTENIDO =
            "h1, h2, h3, h4, h5, h6, p, li, blockquote, .vox-tabla-accesible"
    }

    // Limpia el documento y extrae su título y párrafos relevantes
    fun extraer(documentoClonado: Document, url: String): ContenidoExtraido {
        // Elimina secciones publicitarias, menús y otros bloques de ruido
        limpiarElementosDeRuido(documentoClonado)

        // Determina el título prioritario del documento
        val titulo = extraerTitulo(documentoClonado)

        // Ejecuta el algoritmo Readability4J para aislar el cuerpo principal
        val parrafos = mutableListOf<ParrafoArticulo>()

        try {
            val analizadorReadability = Readability4J(url, documentoClonado.html())
            val articuloAnalizado = analizadorReadability.parse()

            val contenidoHtml = articuloAnalizado.content
                ?: articuloAnalizado.articleContent?.html()

            if (!contenidoHtml.isNullOrEmpty()) {
                val documentoArticulo = Jsoup.parse(contenidoHtml)
                procesarNodosContenido(documentoArticulo.body(), parrafos)
            }
        } catch (_: Exception) {
            // Usa la extracción directa si el documento tiene estructura atípica
        }

        // Recurre al contenedor principal si el texto obtenido es insuficiente
        if (parrafos.sumOf { it.texto.length } < 150) {
            parrafos.clear()
            val contenedor = documentoClonado.selectFirst("article, [role=main], main, .article-body, .entry-content")
                ?: documentoClonado.body()
            procesarNodosContenido(contenedor, parrafos)
        }

        val textoFinal = parrafos.joinToString("\n\n") { it.texto }

        return ContenidoExtraido(
            titulo = titulo,
            subtitulosYParrafos = parrafos,
            textoPlano = textoFinal
        )
    }

    // Remueve del árbol HTML todos los nodos coincidentes con selectores de ruido
    private fun limpiarElementosDeRuido(documento: Document) {
        documento.select(SELECTOR_RUIDO_UNIFICADO).remove()
    }

    // Obtiene el título desde metadatos OpenGraph, encabezado principal o etiqueta title
    private fun extraerTitulo(documento: Document): String {
        return documento.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?.ifEmpty { null }
            ?: documento.selectFirst("h1")?.text()?.trim()?.ifEmpty { null }
            ?: documento.title().trim().substringBefore(" - ").substringBefore(" | ").ifEmpty { null }
            ?: "Artículo sin título"
    }

    // Recorre los nodos de contenido y agrega párrafos limpios sin duplicar citas
    private fun procesarNodosContenido(contenedor: Element, parrafos: MutableList<ParrafoArticulo>) {
        val elementos = contenedor.select(SELECTOR_NODOS_CONTENIDO)

        for (elemento in elementos) {
            val etiqueta = elemento.tagName().lowercase()

            // Evita duplicar párrafos internos cuando ya se procesó la cita
            if (etiqueta == "p" && elemento.parents().any { it.tagName().equals("blockquote", ignoreCase = true) }) {
                continue
            }

            val texto = limpiarTextoParrafo(elemento.text())
            if (texto.length < 5) continue

            // Descarta frases promocionales o pies de foto residuales
            if (esTextoDeRuido(texto)) continue

            val esEncabezado = etiqueta.length == 2 && etiqueta[0] == 'h' && etiqueta[1] in '1'..'6'
            val esTabla = elemento.hasClass("vox-tabla-accesible")

            parrafos.add(
                ParrafoArticulo(
                    texto = texto,
                    esEncabezado = esEncabezado,
                    esTabla = esTabla
                )
            )
        }
    }

    // Elimina marcas de citas numéricas, enlaces de edición y espacios redundantes
    private fun limpiarTextoParrafo(texto: String): String {
        val sinReferencias = EXPRESION_REFERENCIAS.replace(texto, "")
        val sinEditar = EXPRESION_EDITAR.replace(sinReferencias, "")
        return EXPRESION_ESPACIOS.replace(sinEditar, " ").trim()
    }

    // Identifica textos residuales de créditos, recomendaciones o avisos legales
    private fun esTextoDeRuido(texto: String): Boolean {
        val minusculas = texto.lowercase()
        return minusculas.startsWith("fuente de la imagen") ||
            minusculas.startsWith("pie de foto") ||
            minusculas.startsWith("lee también:") ||
            minusculas.startsWith("en xataka |") ||
            minusculas.startsWith("te recomendamos:") ||
            minusculas.startsWith("suscríbete a") ||
            minusculas.startsWith("copyright ©")
    }
}
