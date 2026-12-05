package com.voxaccess.app.eyetracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Pruebas unitarias para estimación de mirada, calibración y parpadeo largo
class PruebasEstimadorMirada {

    // Comprueba que una mirada neutra proyecte al centro de la pantalla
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

    // Comprueba que la calibración de cinco puntos ajuste los límites
    @Test
    fun calibracionCincoPuntosAdaptaRangoUsuario() {
        val calibracion = CalibracionOcular.desdeMuestrasCincoPuntos(
            centro = 0.02f to -0.01f,
            arribaIzq = -0.22f to -0.20f,
            arribaDer = 0.26f to -0.18f,
            abajoDer = 0.24f to 0.19f,
            abajoIzq = -0.20f to 0.21f
        )

        assertTrue(calibracion.calibrado)
        assertEquals(0.5f, calibracion.mapearX(0.02f, 1.0f), 0.02f)
        assertEquals(0.5f, calibracion.mapearY(-0.01f, 1.0f), 0.02f)
        assertTrue(calibracion.mapearX(-0.22f, 1.0f) < 0.1f)
        assertTrue(calibracion.mapearX(0.26f, 1.0f) > 0.9f)
        assertTrue(calibracion.mapearY(-0.20f, 1.0f) < 0.1f)
        assertTrue(calibracion.mapearY(0.21f, 1.0f) > 0.9f)
    }

    // Comprueba pausa y reanudación de atención ignorando parpadeos breves
    @Test
    fun atencionSePausaAlApartarVistaYReanudaAlRegresar() {
        val estimador = EstimadorMirada()

        // Establece atención visual sostenida sobre la pantalla
        estimador.procesar(MuestraFacial(0L, rostroDetectado = true), CalibracionOcular.POR_DEFECTO, 1.0f)
        val mirando = estimador.procesar(
            MuestraFacial(400L, rostroDetectado = true),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(mirando.mirandoPantalla)

        // Comprueba que un parpadeo corto no pause la atención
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

        // Comprueba pausa tras superar el tiempo sin detectar rostro
        estimador.procesar(MuestraFacial(1000L, rostroDetectado = false), CalibracionOcular.POR_DEFECTO, 1.0f)
        val sinAtencion = estimador.procesar(
            MuestraFacial(2000L, rostroDetectado = false),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(sinAtencion.mirandoPantalla)

        // Comprueba reanudación al recuperar la mirada durante tiempo suficiente
        estimador.procesar(MuestraFacial(2200L, rostroDetectado = true), CalibracionOcular.POR_DEFECTO, 1.0f)
        val reanudado = estimador.procesar(
            MuestraFacial(2600L, rostroDetectado = true),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(reanudado.mirandoPantalla)
    }

    // Comprueba disparo único del parpadeo largo y respeto al refractario
    @Test
    fun parpadeoLargoSoloDisparaTrasDuracionIntencionalYRespetaRefractario() {
        val estimador = EstimadorMirada()

        // Inicia el cierre simultáneo de ambos ojos
        val estadoUno = estimador.procesar(
            MuestraFacial(1000L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(estadoUno.parpadeoLargoReciente)

        // Comprueba que a 250 ms aún no dispara el gesto
        val estadoDos = estimador.procesar(
            MuestraFacial(1250L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(estadoDos.parpadeoLargoReciente)
        assertTrue(estadoDos.progresoParpadeoLargo > 0f)

        // Comprueba que al superar 500 ms dispara una sola vez
        val estadoTres = estimador.procesar(
            MuestraFacial(1520L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertTrue(estadoTres.parpadeoLargoReciente)

        // Comprueba que mantener los ojos cerrados no repita el disparo
        val estadoCuatro = estimador.procesar(
            MuestraFacial(1700L, rostroDetectado = true, cierreOjoIzquierdo = 0.85f, cierreOjoDerecho = 0.85f),
            CalibracionOcular.POR_DEFECTO,
            1.0f
        )
        assertFalse(estadoCuatro.parpadeoLargoReciente)
    }
}
