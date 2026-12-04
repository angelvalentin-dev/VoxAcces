package com.voxaccess.app.eyetracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControladorFijacionOcularTest {

    private val configDefecto = ConfiguracionSeguimientoOcular(
        activo = true,
        tiempoFijacionMs = 700,
        dobleConfirmacionDelicada = true
    )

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

        val e1 = controlador.actualizar(200f, 150f, true, 0f, false, configDefecto, 20f, 1000L)
        assertEquals("btn_play", e1.idBlancoEnfocado)
        assertEquals(0, activaciones)

        val e2 = controlador.actualizar(200f, 150f, true, 0f, false, configDefecto, 20f, 1350L)
        assertEquals(0.5f, e2.progresoFijacion, 0.02f)
        assertEquals(0, activaciones)

        controlador.actualizar(200f, 150f, true, 0f, false, configDefecto, 20f, 1720L)
        assertEquals(1, activaciones)
    }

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

        // 15 px fuera del borde izquierdo, dentro de la tolerancia de 24 px
        controlador.actualizar(85f, 560f, true, 0f, false, configDefecto, 24f, 2000L)
        controlador.actualizar(85f, 560f, true, 0f, false, configDefecto, 24f, 2750L)
        assertTrue(activado)
    }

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

        // Mirar el área del fondo mientras existe un modal abierto no debe disparar el fondo
        controlador.actualizar(250f, 250f, true, 0f, false, configDefecto, 20f, 1000L)
        controlador.actualizar(250f, 250f, true, 0f, false, configDefecto, 20f, 2000L)
        assertEquals(false, fondoActivado)

        // Mirar el botón del modal sí lo dispara
        controlador.actualizar(700f, 650f, true, 0f, false, configDefecto, 20f, 2100L)
        controlador.actualizar(700f, 650f, true, 0f, false, configDefecto, 20f, 2900L)
        assertTrue(modalActivado)
    }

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

        // Completar la fijación inicial NO borra todavía
        controlador.actualizar(200f, 150f, true, 0f, false, configDefecto, 20f, 1000L)
        val estadoConPendiente = controlador.actualizar(200f, 150f, true, 0f, false, configDefecto, 20f, 1750L)
        assertEquals(false, borrado)
        assertNotNull(estadoConPendiente.confirmacionPendiente)

        // Un parpadeo largo sí ejecuta la acción y limpia la confirmación pendiente
        val estadoTrasConfirmar = controlador.actualizar(200f, 150f, true, 1f, true, configDefecto, 20f, 2300L)
        assertTrue(borrado)
        assertNull(estadoTrasConfirmar.confirmacionPendiente)
    }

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

        controlador.actualizar(200f, 100f, true, 0f, false, configDefecto, 20f, 1000L)
        controlador.actualizar(200f, 100f, true, 0f, false, configDefecto, 20f, 1750L)
        assertEquals(false, ejecutado)

        assertTrue(controlador.activarPorPulsadorExterno(2000L))
        assertTrue(ejecutado)
        assertNull(controlador.obtenerConfirmacionPendiente())
    }
}
