package com.voxaccess.app.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
}
