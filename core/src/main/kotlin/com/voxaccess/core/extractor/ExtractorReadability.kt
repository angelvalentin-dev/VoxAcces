package com.voxaccess.core.extractor

import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

data class ContenidoExtraido(
    val titulo: String,
    val subtitulosYParrafos: List<ParrafoArticulo>,
    val textoPlano: String
)

data class ParrafoArticulo(
    val texto: String,
    val esEncabezado: Boolean = false,
    val esTabla: Boolean = false
)

class ExtractorReadability {

    companion object {
        // Expresiones regulares precompiladas
        private val REGEX_REFERENCIAS = Regex("\\[\\d+\\]")
        private val REGEX_EDITAR = Regex("\\[editar\\]", RegexOption.IGNORE_CASE)
        private val REGEX_ESPACIOS = Regex("\\s+")

        // 24 selectores de ruido reunidos en una sola pasada sobre el DOM,
        // respetando encabezados internos dentro de <article> o <main>.
        private val SELECTORES_RUIDO = listOf(
            "script", "style", "noscript", "sup.reference",
            "nav", "header:not(article header):not(main header)", "footer", "aside", "form", "iframe",
            ".cookie", ".cookies", "#cookie-banner", ".ad", ".ads",
            ".advertisement", ".banner-ad", ".social-share", ".share-buttons",
            ".mw-editsection", ".reference", ".reflist", ".navbox",
            ".sidebar", ".comments", "#comments", ".related-posts",
            ".te-recomendamos", ".en-xataka"
        )

        private val SELECTOR_RUIDO_UNIFICADO: String = SELECTORES_RUIDO.joinToString(", ")

        private const val SELECTOR_NODOS_CONTENIDO =
            "h1, h2, h3, h4, h5, h6, p, li, blockquote, .vox-tabla-accesible"
    }

    fun extraer(docClonado: Document, url: String): ContenidoExtraido {
        // Limpieza inicial del DOM en una sola pasada
        limpiarElementosDeRuido(docClonado)

        // Título prioritario
        val titulo = extraerTitulo(docClonado)

        // Extracción con Readability4J
        val parrafos = mutableListOf<ParrafoArticulo>()

        try {
            val readability = Readability4J(url, docClonado.html())
            val article = readability.parse()

            val contentHtml = article.content
                ?: article.articleContent?.html()

            if (!contentHtml.isNullOrEmpty()) {
                val docArticulo = Jsoup.parse(contentHtml)
                procesarNodosContenido(docArticulo.body(), parrafos)
            }
        } catch (_: Exception) {
            // Documento atípico: se usa la extracción directa
        }

        // Si hay poco texto, extraer directamente de <article> o <main>
        if (parrafos.sumOf { it.texto.length } < 150) {
            parrafos.clear()
            val contenedor = docClonado.selectFirst("article, [role=main], main, .article-body, .entry-content")
                ?: docClonado.body()
            procesarNodosContenido(contenedor, parrafos)
        }

        val textoFinal = parrafos.joinToString("\n\n") { it.texto }

        return ContenidoExtraido(
            titulo = titulo,
            subtitulosYParrafos = parrafos,
            textoPlano = textoFinal
        )
    }

    private fun limpiarElementosDeRuido(doc: Document) {
        doc.select(SELECTOR_RUIDO_UNIFICADO).remove()
    }

    private fun extraerTitulo(doc: Document): String {
        return doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?.ifEmpty { null }
            ?: doc.selectFirst("h1")?.text()?.trim()?.ifEmpty { null }
            ?: doc.title().trim().substringBefore(" - ").substringBefore(" | ").ifEmpty { null }
            ?: "Artículo sin título"
    }

    private fun procesarNodosContenido(contenedor: Element, parrafos: MutableList<ParrafoArticulo>) {
        val elementos = contenedor.select(SELECTOR_NODOS_CONTENIDO)

        for (elem in elementos) {
            val tag = elem.tagName().lowercase()

            // Evitar duplicar párrafos contenidos dentro de un blockquote ya procesado
            if (tag == "p" && elem.parents().any { it.tagName().equals("blockquote", ignoreCase = true) }) {
                continue
            }

            val texto = limpiarTextoParrafo(elem.text())
            if (texto.length < 5) continue

            // Descartar textos de ruido que quedan en párrafos
            if (esTextoDeRuido(texto)) continue

            val esEncabezado = tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6'
            val esTabla = elem.hasClass("vox-tabla-accesible")

            parrafos.add(
                ParrafoArticulo(
                    texto = texto,
                    esEncabezado = esEncabezado,
                    esTabla = esTabla
                )
            )
        }
    }

    private fun limpiarTextoParrafo(texto: String): String {
        val sinReferencias = REGEX_REFERENCIAS.replace(texto, "")
        val sinEditar = REGEX_EDITAR.replace(sinReferencias, "")
        return REGEX_ESPACIOS.replace(sinEditar, " ").trim()
    }

    private fun esTextoDeRuido(texto: String): Boolean {
        val lower = texto.lowercase()
        return lower.startsWith("fuente de la imagen") ||
            lower.startsWith("pie de foto") ||
            lower.startsWith("lee también:") ||
            lower.startsWith("en xataka |") ||
            lower.startsWith("te recomendamos:") ||
            lower.startsWith("suscríbete a") ||
            lower.startsWith("copyright ©")
    }
}
