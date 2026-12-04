package com.voxaccess.app.eyetracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimadorMiradaTest {

    @Test
    fun miradaCentradaMapeaAlCentroDePantalla() {
        val estimador = EstimadorMirada()
        val estado = estimador.procesar(
            muestra = MuestraFacial(marcaTiempoMs = 100L, rostroDetectado = true),
            calibracion = CalibracionOcular.POR_DEFECTO,
            sensibilidad = 1.0f
        )

        assertTrue(estado.rostroDetectado)
        assertEquals(0.5f, estado.xNormalizada, 0.02f)
        assertEquals(0.5f, estado.yNormalizada, 0.02f)
    }

    @Test
    fun calibracionCincoPuntosAdaptaRangoUsuario() {
        val cal = CalibracionOcular.desdeMuestrasCincoPuntos(
            centro = 0.02f to -0.01f,
            arribaIzq = -0.22f to -0.20f,
            arribaDer = 0.26f to -0.18f,
            abajoDer = 0.24f to 0.19f,
            abajoIzq = -0.20f to 0.21f
        )

        assertTrue(cal.calibrado)
        assertEquals(0.5f, cal.mapearX(0.02f, 1.0f), 0.02f)
        assertEquals(0.5f, cal.mapearY(-0.01f, 1.0f), 0.02f)
        assertTrue(cal.mapearX(-0.22f, 1.0f) < 0.1f)
        assertTrue(cal.mapearX(0.26f, 1.0f) > 0.9f)
        assertTrue(cal.mapearY(-0.20f, 1.0f) < 0.1f)
        assertTrue(cal.mapearY(0.21f, 1.0f) > 0.9f)
    }

    @Test
    fun atencionSePausaAlApartarVistaYReanudaAlRegresar() {
        val estimador = EstimadorMirada()

        // Mirando la pantalla el tiempo suficiente para establecer atención activa
        estimador.procesar(MuestraFacial(0L, rostroDetectado = true), CalibracionOcular.POR_DEFECTO, 1.0f)
        val mirando = estimador.procesar(
            MuestraFacial(400L, rostroDetectado = true),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(mirando.mirandoPantalla)

        // Parpadeo corto (200 ms) NO debe marcar ausencia de mirada
        estimador.procesar(
            MuestraFacial(500L, rostroDetectado = true, cierreOjoIzquierdo = 0.9f, cierreOjoDerecho = 0.9f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        val trasParpadeoCorto = estimador.procesar(
            MuestraFacial(700L, rostroDetectado = true, cierreOjoIzquierdo = 0.0f, cierreOjoDerecho = 0.0f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(trasParpadeoCorto.mirandoPantalla)

        // Apartar la vista durante > 900 ms debe pausar la atención
        estimador.procesar(MuestraFacial(1000L, rostroDetectado = false), CalibracionOcular.POR_DEFECTO, 1.0f)
        val sinAtencion = estimador.procesar(
            MuestraFacial(2000L, rostroDetectado = false),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(sinAtencion.mirandoPantalla)

        // Regresar la mirada >= 350 ms reanuda la atención
        estimador.procesar(MuestraFacial(2200L, rostroDetectado = true), CalibracionOcular.POR_DEFECTO, 1.0f)
        val reanudado = estimador.procesar(
            MuestraFacial(2600L, rostroDetectado = true),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(reanudado.mirandoPantalla)
    }

    @Test
    fun parpadeoLargoSoloDisparaTrasDuracionIntencionalYRespetaRefractario() {
        val estimador = EstimadorMirada()

        // Cierre inicial
        val e1 = estimador.procesar(
            MuestraFacial(1000L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(e1.parpadeoLargoReciente)

        // 250 ms todavía es parpadeo normal
        val e2 = estimador.procesar(
            MuestraFacial(1250L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(e2.parpadeoLargoReciente)
        assertTrue(e2.progresoParpadeoLargo > 0f)

        // 520 ms dispara una sola vez
        val e3 = estimador.procesar(
            MuestraFacial(1520L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(e3.parpadeoLargoReciente)

        // Seguir con ojos cerrados no debe volver a disparar
        val e4 = estimador.procesar(
            MuestraFacial(1700L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(e4.parpadeoLargoReciente)
    }
}
