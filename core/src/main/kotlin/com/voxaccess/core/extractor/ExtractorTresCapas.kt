package com.voxaccess.core.extractor

import com.voxaccess.core.model.ArticuloWeb
import com.voxaccess.core.model.FuenteExtraccion
import com.voxaccess.core.model.Oracion
import com.voxaccess.core.segmentation.ProcesadorSSML
import org.jsoup.Jsoup
import java.util.UUID

// Señala que no se pudo extraer un artículo legible del contenido recibido
class ExcepcionExtraccionFallida(mensaje: String) : Exception(mensaje)

// Coordina la extracción por capas usando JSON-LD, tablas accesibles y Readability
class ExtractorTresCapas(
    private val extractorJsonLd: ExtractorJsonLd = ExtractorJsonLd(),
    private val conversorTablas: ConversorTablasAccesibles = ConversorTablasAccesibles(),
    private val extractorReadability: ExtractorReadability = ExtractorReadability(),
    private val procesadorSSML: ProcesadorSSML = ProcesadorSSML()
) {

    companion object {
        // Expresiones para contar palabras y dividir texto directo en párrafos
        private val EXPRESION_ESPACIOS = Regex("\\s+")
        private val EXPRESION_SALTOS_PARRAFO = Regex("\\r?\\n\\s*\\r?\\n+")
    }

    // Extrae metadatos, contenido limpio y oraciones SSML desde código HTML
    fun extraerArticulo(
        html: String,
        urlOriginal: String,
        tiempoDescargaMs: Long = 0L
    ): ArticuloWeb {
        val documento = Jsoup.parse(html, urlOriginal)

        // Capa 1: analiza metadatos estructurados en bloques JSON-LD
        val datosJsonLd = extractorJsonLd.extraer(documento)

        val idiomaDetectado = datosJsonLd?.idioma
            ?: documento.selectFirst("html")?.attr("lang")?.take(2)?.lowercase()
            ?: documento.selectFirst("meta[http-equiv=content-language]")?.attr("content")?.take(2)?.lowercase()
            ?: "es"

        var titulo = datosJsonLd?.titulo
        val autor = datosJsonLd?.autor
        val fecha = datosJsonLd?.fechaPublicacion

        val todasLasOraciones = mutableListOf<Oracion>()
        var fuente = FuenteExtraccion.COMBINADA
        var textoCompleto = ""
        var huboTablas = false

        // Usa el cuerpo de JSON-LD cuando contiene un artículo completo
        val cuerpoJsonLd = datosJsonLd?.cuerpoArticulo
        if (!cuerpoJsonLd.isNullOrEmpty() && cuerpoJsonLd.length >= 300) {
            fuente = FuenteExtraccion.JSON_LD
            textoCompleto = cuerpoJsonLd
            if (titulo.isNullOrBlank()) {
                titulo = documento.title().ifBlank { "Artículo web" }
            }

            var indiceGlobal = 1

            // Inserta el título como primera oración encabezada
            todasLasOraciones.addAll(
                procesadorSSML.procesarTexto(
                    texto = titulo,
                    idioma = idiomaDetectado,
                    indiceInicial = indiceGlobal,
                    esEncabezado = true
                )
            )
            indiceGlobal += todasLasOraciones.size

            // Segmenta el cuerpo del artículo en oraciones con marcado SSML
            val oracionesCuerpo = procesadorSSML.procesarTexto(
                texto = cuerpoJsonLd,
                idioma = idiomaDetectado,
                indiceInicial = indiceGlobal
            )
            todasLasOraciones.addAll(oracionesCuerpo)
        } else {
            // Capa 2: convierte tablas accesibles y extrae contenido con Readability
            fuente = FuenteExtraccion.READABILITY
            val documentoParaReadability = documento.clone()

            // Transforma tablas HTML en texto lineal comprensible
            val tablasModificadas = conversorTablas.convertirTablasEnDocumento(documentoParaReadability)
            huboTablas = tablasModificadas > 0

            // Extrae el texto principal libre de elementos de ruido
            val contenidoReadability = extractorReadability.extraer(documentoParaReadability, urlOriginal)

            if (titulo.isNullOrBlank()) {
                titulo = contenidoReadability.titulo.ifBlank { documento.title().ifBlank { "Artículo web" } }
            }

            var indiceGlobal = 1

            // Inserta el título como primera oración encabezada
            todasLasOraciones.addAll(
                procesadorSSML.procesarTexto(
                    texto = titulo,
                    idioma = idiomaDetectado,
                    indiceInicial = indiceGlobal,
                    esEncabezado = true
                )
            )
            indiceGlobal += todasLasOraciones.size

            // Procesa cada párrafo y tabla convertida en oraciones reproducibles
            for (parrafo in contenidoReadability.subtitulosYParrafos) {
                val oracionesParrafo = procesadorSSML.procesarTexto(
                    texto = parrafo.texto,
                    idioma = idiomaDetectado,
                    indiceInicial = indiceGlobal,
                    esEncabezado = parrafo.esEncabezado,
                    esTabla = parrafo.esTabla
                )
                todasLasOraciones.addAll(oracionesParrafo)
                indiceGlobal += oracionesParrafo.size
            }

            textoCompleto = contenidoReadability.textoPlano
        }

        val totalPalabras = textoCompleto.split(EXPRESION_ESPACIOS).count { it.isNotBlank() }

        // Verifica que exista contenido suficiente para considerarse un artículo legible
        if (totalPalabras < 25 && todasLasOraciones.size <= 2) {
            throw ExcepcionExtraccionFallida(
                "No se encontró un artículo legible en este enlace. La página puede requerir JavaScript o ser una portada."
            )
        }

        return ArticuloWeb(
            id = UUID.nameUUIDFromBytes(urlOriginal.toByteArray()).toString(),
            urlOriginal = urlOriginal,
            urlCanonica = documento.selectFirst("link[rel=canonical]")?.attr("href")?.ifBlank { null } ?: urlOriginal,
            titulo = titulo ?: "Artículo web",
            autor = autor,
            fechaPublicacion = fecha,
            idioma = idiomaDetectado,
            textoCompleto = textoCompleto,
            oraciones = todasLasOraciones,
            fuenteExtraccion = fuente,
            tiempoDescargaMs = tiempoDescargaMs,
            totalPalabras = totalPalabras,
            tieneTablasAccesibles = huboTablas
        )
    }

    // Construye un artículo reproducible directamente desde texto ingresado por el usuario
    fun extraerDesdeTextoDirecto(
        texto: String,
        tituloOpcional: String? = null,
        idioma: String = "es"
    ): ArticuloWeb {
        val limpio = texto.trim()
        if (limpio.isEmpty()) {
            throw ExcepcionExtraccionFallida(
                "El texto pegado está vacío. Pega o escribe el contenido que deseas escuchar."
            )
        }

        val parrafos = limpio.split(EXPRESION_SALTOS_PARRAFO)
            .map { EXPRESION_ESPACIOS.replace(it, " ").trim() }
            .filter { it.isNotEmpty() }

        val todasLasOraciones = mutableListOf<Oracion>()
        var indiceGlobal = 1

        val titulo = tituloOpcional?.trim()?.ifEmpty { null }
            ?: parrafos.firstOrNull()?.take(80)?.let { primera ->
                if (primera.length == 80) "$primera…" else primera
            }
            ?: "Texto pegado"

        // Segmenta cada párrafo pegado en oraciones individuales con SSML
        for (parrafo in parrafos) {
            val oracionesParrafo = procesadorSSML.procesarTexto(
                texto = parrafo,
                idioma = idioma,
                indiceInicial = indiceGlobal
            )
            todasLasOraciones.addAll(oracionesParrafo)
            indiceGlobal += oracionesParrafo.size
        }

        if (todasLasOraciones.isEmpty()) {
            throw ExcepcionExtraccionFallida(
                "No se encontraron oraciones legibles en el texto ingresado."
            )
        }

        val textoCompleto = parrafos.joinToString("\n\n")
        val totalPalabras = textoCompleto.split(EXPRESION_ESPACIOS).count { it.isNotBlank() }

        return ArticuloWeb(
            id = UUID.nameUUIDFromBytes("texto_directo:$textoCompleto".toByteArray()).toString(),
            urlOriginal = "texto://directo",
            urlCanonica = "texto://directo",
            titulo = titulo,
            idioma = idioma,
            textoCompleto = textoCompleto,
            oraciones = todasLasOraciones,
            fuenteExtraccion = FuenteExtraccion.TEXTO_DIRECTO,
            tiempoDescargaMs = 0L,
            totalPalabras = totalPalabras,
            tieneTablasAccesibles = false
        )
    }
}
