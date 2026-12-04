package com.voxaccess.app.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.voxaccess.app.eyetracking.CalibracionOcular
import com.voxaccess.app.eyetracking.ConstantesOculares
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Pruebas de persistencia para preferencias de accesibilidad, bienvenida y posición de lectura
class PreferenciasAppTest {

    @get:Rule
    val carpetaTemporal = TemporaryFolder()

    private lateinit var alcancePrueba: CoroutineScope
    private lateinit var preferencias: PreferenciasApp

    @Before
    fun configurar() {
        alcancePrueba = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val almacen = PreferenceDataStoreFactory.create(
            scope = alcancePrueba,
            produceFile = { carpetaTemporal.newFile("voxaccess_test.preferences_pb") }
        )
        preferencias = PreferenciasApp(almacen)
    }

    @After
    fun limpiar() {
        alcancePrueba.cancel()
    }

    @Test
    fun valoresInicialesDeAccesibilidadSonPorDefecto() = runBlocking {
        assertFalse(preferencias.flujoAltoContraste.first())
        assertEquals(1.0f, preferencias.flujoEscalaTexto.first(), 0.001f)
        assertFalse(preferencias.flujoBienvenidaVista.first())
        assertEquals(1.5f, preferencias.flujoVelocidadInicial.first(), 0.001f)
    }

    @Test
    fun guardarAltoContrastePersisteEstado() = runBlocking {
        preferencias.guardarAltoContraste(true)
        assertTrue(preferencias.flujoAltoContraste.first())

        preferencias.guardarAltoContraste(false)
        assertFalse(preferencias.flujoAltoContraste.first())
    }

    @Test
    fun guardarEscalaTextoPersisteYAcotaValores() = runBlocking {
        preferencias.guardarEscalaTexto(1.5f)
        assertEquals(1.5f, preferencias.flujoEscalaTexto.first(), 0.001f)

        preferencias.guardarEscalaTexto(0.25f)
        assertEquals(1.0f, preferencias.flujoEscalaTexto.first(), 0.001f)

        preferencias.guardarEscalaTexto(3.0f)
        assertEquals(2.0f, preferencias.flujoEscalaTexto.first(), 0.001f)
    }

    @Test
    fun guardarVelocidadRespetaLimitesConfigurados() = runBlocking {
        preferencias.guardarVelocidad(0.2f)
        assertEquals(PreferenciasApp.VELOCIDAD_MINIMA, preferencias.flujoVelocidadInicial.first(), 0.001f)

        preferencias.guardarVelocidad(4.0f)
        assertEquals(PreferenciasApp.VELOCIDAD_MAXIMA, preferencias.flujoVelocidadInicial.first(), 0.001f)

        preferencias.guardarVelocidad(PreferenciasApp.VELOCIDAD_POR_DEFECTO)
        assertEquals(1.5f, preferencias.flujoVelocidadInicial.first(), 0.001f)
    }

    @Test
    fun guardarBienvenidaYPosicionLecturaPersistenCorrectamente() = runBlocking {
        preferencias.guardarBienvenidaVista(true)
        assertTrue(preferencias.flujoBienvenidaVista.first())

        preferencias.guardarPosicionLectura("art-42", 7)
        val pos = preferencias.flujoPosicionLectura.first()
        assertEquals("art-42", pos.articuloId)
        assertEquals(7, pos.indiceOracion)

        preferencias.limpiarPosicionLectura()
        val posLimpia = preferencias.flujoPosicionLectura.first()
        assertEquals("", posLimpia.articuloId)
        assertEquals(0, posLimpia.indiceOracion)
    }

    @Test
    fun configuracionOcularPersisteYAcotaTiempoDeFijacionYCalibracion() = runBlocking {
        val inicial = preferencias.flujoConfiguracionOcular.first()
        assertFalse(inicial.activo)
        assertEquals(ConstantesOculares.TIEMPO_FIJACION_DEFECTO_MS, inicial.tiempoFijacionMs)
        assertTrue(inicial.pausaAutomaticaMirada)
        assertTrue(inicial.dobleConfirmacionDelicada)
        assertFalse(preferencias.flujoTutorialOcularVisto.first())

        preferencias.guardarSeguimientoOcularActivo(true)
        preferencias.guardarTiempoFijacionOcular(950) // debe acotarse a 800 ms
        preferencias.guardarPausaAutomaticaMirada(false)
        preferencias.guardarDobleConfirmacionOcular(false)
        preferencias.guardarSensibilidadOcular(1.4f)
        preferencias.guardarTutorialOcularVisto(true)
        preferencias.guardarCalibracionOcular(
            CalibracionOcular(
                minX = -0.25f,
                maxX = 0.25f,
                minY = -0.20f,
                maxY = 0.20f,
                centroX = 0.01f,
                centroY = -0.02f,
                calibrado = true
            )
        )

        val actualizada = preferencias.flujoConfiguracionOcular.first()
        assertTrue(actualizada.activo)
        assertEquals(ConstantesOculares.TIEMPO_FIJACION_MAXIMO_MS, actualizada.tiempoFijacionMs)
        assertFalse(actualizada.pausaAutomaticaMirada)
        assertFalse(actualizada.dobleConfirmacionDelicada)
        assertEquals(1.4f, actualizada.sensibilidad, 0.01f)
        assertTrue(actualizada.calibracion.calibrado)
        assertTrue(preferencias.flujoTutorialOcularVisto.first())

        preferencias.guardarTiempoFijacionOcular(200) // debe acotarse a 600 ms
        assertEquals(
            ConstantesOculares.TIEMPO_FIJACION_MINIMO_MS,
            preferencias.flujoConfiguracionOcular.first().tiempoFijacionMs
        )

        preferencias.restablecerCalibracionOcular()
        assertFalse(preferencias.flujoConfiguracionOcular.first().calibracion.calibrado)
    }
}
