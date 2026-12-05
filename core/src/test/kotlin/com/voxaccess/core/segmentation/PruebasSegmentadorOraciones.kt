package com.voxaccess.core.segmentation

import org.junit.Assert.*
import org.junit.Test

// Pruebas unitarias para la segmentación de oraciones y generación SSML
class PruebasSegmentadorOraciones {

    // Instancias bajo prueba del segmentador y del procesador SSML
    private val segmentador = SegmentadorOraciones()
    private val procesadorSSML = ProcesadorSSML(segmentador)

    // Verifica la protección de abreviaturas y decimales en español
    @Test
    fun pruebaAbreviaturasYDecimalesEnEspanol_CP11() {
        val texto = "El Dr. Pérez y la Sra. Gómez viajaron a EE. UU. en la pág. 14 del informe. La constante pi vale 3.14 aproximadamente."
        val oraciones = segmentador.segmentar(texto, "es")

        assertEquals(2, oraciones.size)
        assertEquals("El Dr. Pérez y la Sra. Gómez viajaron a EE. UU. en la pág. 14 del informe.", oraciones[0])
        assertEquals("La constante pi vale 3.14 aproximadamente.", oraciones[1])
    }

    // Verifica que fechas, decimales y siglas no partan oraciones
    @Test
    fun pruebaFechasDecimalesYSiglasEnEspanolEIngles() {
        val textoEs = "El 25.11.2026 la O.N.U. publicó el informe con una tasa de 98.6 por ciento. El documento incluye datos de S.A. de C.V. en México."
        val oracionesEs = segmentador.segmentar(textoEs, "es")
        assertEquals(2, oracionesEs.size)
        assertTrue(oracionesEs[0].contains("25.11.2026"))
        assertTrue(oracionesEs[0].contains("98.6"))

        val textoEn = "Mr. Smith and Dr. Jones visited the U.S.A. with e.g. 4.75 million users. Mrs. Brown earned her Ph.D. in accessibility."
        val oracionesEn = segmentador.segmentar(textoEn, "en")
        assertEquals(2, oracionesEn.size)
        assertTrue(oracionesEn[0].contains("Mr. Smith"))
        assertTrue(oracionesEn[0].contains("4.75"))
        assertTrue(oracionesEn[1].contains("Mrs. Brown"))
    }

    // Verifica la estructura XML y el escapado de caracteres en SSML
    @Test
    fun pruebaGeneracionSSMLBienFormado() {
        val oraciones = procesadorSSML.procesarTexto(
            texto = "Título del artículo & noticias. Primera oración completa.",
            idioma = "es",
            indiceInicial = 1
        )

        assertEquals(2, oraciones.size)
        assertEquals(1, oraciones[0].indice)
        assertTrue(oraciones[0].marcadoSSML.startsWith("<speak><s>"))
        assertTrue(oraciones[0].marcadoSSML.endsWith("</speak>"))
        // Comprueba el escapado correcto de caracteres especiales XML
        assertTrue(oraciones[0].marcadoSSML.contains("&amp;"))
    }
}
