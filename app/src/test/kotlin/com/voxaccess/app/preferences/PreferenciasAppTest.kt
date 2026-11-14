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

// Pruebas de persistencia para las nuevas preferencias visuales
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
}
