package com.voxaccess.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Pruebas unitarias para paletas de contraste y utilidades tipográficas
class PruebasTemaAccesibilidad {

    // Comprueba que la paleta estándar conserve colores oscuros sin borde
    @Test
    fun paletaEstandarUsaColoresBaseSinAltoContraste() {
        val paleta = obtenerPaletaColores(altoContraste = false)

        assertFalse(paleta.esAltoContraste)
        assertEquals(FondoOscuro, paleta.fondo)
        assertEquals(SuperficieOscura, paleta.superficie)
        assertEquals(NaranjaVox, paleta.primario)
        assertEquals(VerdeVox, paleta.secundario)
        assertEquals(Color.Transparent, paleta.bordeSuperficie)
    }

    // Comprueba que la paleta de alto contraste use negro puro
    @Test
    fun paletaAltoContrasteUsaNegroPuroYAcentosVivos() {
        val paleta = obtenerPaletaColores(altoContraste = true)

        assertTrue(paleta.esAltoContraste)
        assertEquals(Color(0xFF000000), paleta.fondo)
        assertEquals(Color(0xFF000000), paleta.superficie)
        assertEquals(Color(0xFF000000), paleta.varianteSuperficie)
        assertEquals(AmarilloAltoContraste, paleta.primario)
        assertEquals(VerdeAltoContraste, paleta.secundario)
        assertEquals(Color(0xFF000000), paleta.textoSobreAcento)
        assertEquals(BordeAltoContraste, paleta.bordeSuperficie)
    }

    // Comprueba que la normalización respete límites y saltos de escala
    @Test
    fun normalizarEscalaTextoRespetaLimitesYPasos() {
        assertEquals(1.0f, normalizarEscalaTexto(0.5f), 0.001f)
        assertEquals(1.0f, normalizarEscalaTexto(1.0f), 0.001f)
        assertEquals(1.25f, normalizarEscalaTexto(1.25f), 0.001f)
        assertEquals(1.5f, normalizarEscalaTexto(1.48f), 0.001f)
        assertEquals(1.75f, normalizarEscalaTexto(1.75f), 0.001f)
        assertEquals(2.0f, normalizarEscalaTexto(2.0f), 0.001f)
        assertEquals(2.0f, normalizarEscalaTexto(3.0f), 0.001f)
    }

    // Comprueba el límite máximo de escala aplicado a barras
    @Test
    fun calcularEscalaBarraLimitaCrecimientoEnBarras() {
        assertEquals(1.0f, calcularEscalaBarra(1.0f), 0.001f)
        assertEquals(1.25f, calcularEscalaBarra(1.25f), 0.001f)
        assertEquals(ESCALA_BARRA_MAXIMA, calcularEscalaBarra(1.5f), 0.001f)
        assertEquals(ESCALA_BARRA_MAXIMA, calcularEscalaBarra(2.0f), 0.001f)
    }

    // Comprueba el formato porcentual para cada paso tipográfico permitido
    @Test
    fun formatearPorcentajeTextoMuestraValoresEsperados() {
        assertEquals("100%", formatearPorcentajeTexto(1.0f))
        assertEquals("125%", formatearPorcentajeTexto(1.25f))
        assertEquals("150%", formatearPorcentajeTexto(1.5f))
        assertEquals("175%", formatearPorcentajeTexto(1.75f))
        assertEquals("200%", formatearPorcentajeTexto(2.0f))
    }

    // Comprueba la multiplicación exacta de una unidad tipográfica sp
    @Test
    fun escalarUnidadTextoMultiplicaCorrectamente() {
        assertEquals(30f, 20.sp.escalar(1.5f).value, 0.001f)
        assertEquals(40f, 20.sp.escalar(2.0f).value, 0.001f)
    }
}
