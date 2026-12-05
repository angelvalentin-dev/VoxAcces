package com.voxaccess.app.eyetracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pruebas unitarias para selección por fijación ocular y doble confirmación
class PruebasControladorFijacionOcular {

    // Configuración base compartida por los casos de prueba
    private val configuracionDefecto = ConfiguracionSeguimientoOcular(
        activo = true,
        tiempoFijacionMs = 700,
        dobleConfirmacionDelicada = true
    )

    // Comprueba que la fijación prolongada dispare el control al completarse
    @Test
    fun fijacionActivaControlTrasTiempoConfigurado() {
        var activaciones = 0
        val controlador = ControladorFijacionOcular()
        controlador.registrarBlanco(
            BlancoOcular(
                id = "btn_play",
                etiqueta = "Reproducir",
                rectangulo = RectanguloPantalla(100f, 100f, 300f, 200f),
                accion = { activaciones++ }
            )
        )

        val estadoUno = controlador.actualizar(200f, 150f, true, 0f, false, configuracionDefecto, 20f, 1000L)
        assertEquals("btn_play", estadoUno.idBlancoEnfocado)
        assertEquals(0, activaciones)

        val estadoDos = controlador.actualizar(200f, 150f, true, 0f, false, configuracionDefecto, 20f, 1350L)
        assertEquals(0.5f, estadoDos.progresoFijacion, 0.02f)
        assertEquals(0, activaciones)

        controlador.actualizar(200f, 150f, true, 0f, false, configuracionDefecto, 20f, 1720L)
        assertEquals(1, activaciones)
    }

    // Comprueba que el margen angular absorba desviaciones cercanas al borde
    @Test
    fun margenDeErrorAngularAbsorbeDesviacionCercanaAlBorde() {
        var activado = false
        val controlador = ControladorFijacionOcular()
        controlador.registrarBlanco(
            BlancoOcular(
                id = "tab_entrada",
                etiqueta = "Entrada",
                rectangulo = RectanguloPantalla(100f, 500f, 300f, 620f),
                accion = { activado = true }
            )
        )

        // Apunta dentro del margen de tolerancia fuera del borde izquierdo
        controlador.actualizar(85f, 560f, true, 0f, false, configuracionDefecto, 24f, 2000L)
        controlador.actualizar(85f, 560f, true, 0f, false, configuracionDefecto, 24f, 2750L)
        assertTrue(activado)
    }

    // Comprueba que una capa modal bloquee blancos de la pantalla inferior
    @Test
    fun capaModalBloqueaBlancosDePantallaPrincipal() {
        var fondoActivado = false
        var modalActivado = false
        val controlador = ControladorFijacionOcular()

        controlador.registrarBlanco(
            BlancoOcular(
                id = "fondo",
                etiqueta = "Fondo",
                rectangulo = RectanguloPantalla(0f, 0f, 500f, 500f),
                capa = ControladorFijacionOcular.CAPA_PRINCIPAL,
                accion = { fondoActivado = true }
            )
        )
        controlador.registrarBlanco(
            BlancoOcular(
                id = "modal_btn",
                etiqueta = "Botón modal",
                rectangulo = RectanguloPantalla(600f, 600f, 800f, 700f),
                capa = ControladorFijacionOcular.CAPA_MODAL,
                accion = { modalActivado = true }
            )
        )

        // Verifica que mirar el fondo no active controles bloqueados
        controlador.actualizar(250f, 250f, true, 0f, false, configuracionDefecto, 20f, 1000L)
        controlador.actualizar(250f, 250f, true, 0f, false, configuracionDefecto, 20f, 2000L)
        assertEquals(false, fondoActivado)

        // Verifica que mirar el control del modal sí lo active
        controlador.actualizar(700f, 650f, true, 0f, false, configuracionDefecto, 20f, 2100L)
        controlador.actualizar(700f, 650f, true, 0f, false, configuracionDefecto, 20f, 2900L)
        assertTrue(modalActivado)
    }

    // Comprueba que una acción delicada requiera confirmación por parpadeo largo
    @Test
    fun accionDelicadaPideDobleConfirmacionYSeEjecutaConParpadeoLargo() {
        var borrado = false
        val controlador = ControladorFijacionOcular()
        controlador.registrarBlanco(
            BlancoOcular(
                id = "borrar_articulos",
                etiqueta = "Borrar artículos guardados",
                rectangulo = RectanguloPantalla(100f, 100f, 400f, 200f),
                requiereDobleConfirmacion = true,
                descripcionConfirmacion = "Se eliminarán todos los artículos.",
                accion = { borrado = true }
            )
        )

        // Comprueba que la primera fijación deje la acción en espera
        controlador.actualizar(200f, 150f, true, 0f, false, configuracionDefecto, 20f, 1000L)
        val estadoConPendiente = controlador.actualizar(200f, 150f, true, 0f, false, configuracionDefecto, 20f, 1750L)
        assertEquals(false, borrado)
        assertNotNull(estadoConPendiente.confirmacionPendiente)

        // Comprueba que el parpadeo largo ejecute y limpie la confirmación
        val estadoTrasConfirmar = controlador.actualizar(200f, 150f, true, 1f, true, configuracionDefecto, 20f, 2300L)
        assertTrue(borrado)
        assertNull(estadoTrasConfirmar.confirmacionPendiente)
    }

    // Comprueba que un pulsador externo confirme la acción delicada pendiente
    @Test
    fun pulsadorExternoConfirmaAccionDelicadaPendiente() {
        var ejecutado = false
        val controlador = ControladorFijacionOcular()
        controlador.registrarBlanco(
            BlancoOcular(
                id = "cargar_enlace",
                etiqueta = "Cargar enlace nuevo",
                rectangulo = RectanguloPantalla(50f, 50f, 350f, 150f),
                requiereDobleConfirmacion = true,
                accion = { ejecutado = true }
            )
        )

        controlador.actualizar(200f, 100f, true, 0f, false, configuracionDefecto, 20f, 1000L)
        controlador.actualizar(200f, 100f, true, 0f, false, configuracionDefecto, 20f, 1750L)
        assertEquals(false, ejecutado)

        assertTrue(controlador.activarPorPulsadorExterno(2000L))
        assertTrue(ejecutado)
        assertNull(controlador.obtenerConfirmacionPendiente())
    }
}
