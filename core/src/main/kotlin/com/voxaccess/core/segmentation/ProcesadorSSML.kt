package com.voxaccess.core.segmentation

import com.voxaccess.core.model.Oracion

// Convierte texto en oraciones estructuradas con marcado SSML y duración estimada
class ProcesadorSSML(
    private val segmentador: SegmentadorOraciones = SegmentadorOraciones()
) {

    // Segmenta un texto y construye la lista de oraciones con SSML
    fun procesarTexto(
        texto: String,
        idioma: String = "es",
        indiceInicial: Int = 1,
        esEncabezado: Boolean = false,
        esTabla: Boolean = false
    ): List<Oracion> {
        val cadenas = segmentador.segmentar(texto, idioma)
        return cadenas.mapIndexed { desplazamiento, cadena ->
            val indice = indiceInicial + desplazamiento
            val ssml = generarSSML(cadena, esEncabezado)
            val duracion = estimarDuracionMs(cadena)

            Oracion(
                indice = indice,
                textoPlano = cadena,
                marcadoSSML = ssml,
                duracionEstimadaMs = duracion,
                esEncabezado = esEncabezado,
                esElementoTabla = esTabla
            )
        }
    }

    // Genera el marcado SSML 1.1 con pausa según el tipo de oración
    fun generarSSML(texto: String, esEncabezado: Boolean = false): String {
        val escapado = escaparXml(texto)
        val pausa = if (esEncabezado) "400ms" else "250ms"
        return "<speak><s>$escapado</s><break time=\"$pausa\"/></speak>"
    }

    // Estima la duración en milisegundos de una oración a velocidad normal
    fun estimarDuracionMs(texto: String): Long {
        val palabras = texto.trim().split("\\s+".toRegex()).count { it.isNotEmpty() }
        val tiempoPalabras = palabras * 380L
        return (tiempoPalabras + 300L).coerceAtLeast(600L)
    }

    // Reemplaza caracteres especiales reservados para mantener XML válido
    private fun escaparXml(texto: String): String {
        return texto
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
