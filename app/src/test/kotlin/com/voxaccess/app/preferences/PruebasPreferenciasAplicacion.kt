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

// Pruebas unitarias de persistencia para preferencias accesibles y oculares
class PruebasPreferenciasAplicacion {

    // Carpeta temporal aislada para almacenar el archivo de preferencias
    @get:Rule
    val carpetaTemporal = TemporaryFolder()

    // Alcance de corrutinas e instancia bajo prueba de preferencias
    private lateinit var alcancePrueba: CoroutineScope
    private lateinit var preferencias: PreferenciasAplicacion

    // Inicializa un almacén DataStore temporal antes de cada prueba
    @Before
    fun configurar() {
        alcancePrueba = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val almacen = PreferenceDataStoreFactory.create(
            scope = alcancePrueba,
            produceFile = { carpetaTemporal.newFile("voxaccess_test.preferences_pb") }
        )
        preferencias = PreferenciasAplicacion(almacen)
    }

    // Cancela el alcance de corrutinas al concluir cada prueba
    @After
    fun limpiar() {
        alcancePrueba.cancel()
    }

    // Verifica que los ajustes iniciales coincidan con los valores predeterminados
    @Test
    fun valoresInicialesDeAccesibilidadSonPorDefecto() = runBlocking {
        assertFalse(preferencias.flujoAltoContraste.first())
        assertEquals(1.0f, preferencias.flujoEscalaTexto.first(), 0.001f)
        assertFalse(preferencias.flujoBienvenidaVista.first())
        assertEquals(1.5f, preferencias.flujoVelocidadInicial.first(), 0.001f)
    }

    // Verifica la persistencia de activación y desactivación de alto contraste
    @Test
    fun guardarAltoContrastePersisteEstado() = runBlocking {
        preferencias.guardarAltoContraste(true)
        assertTrue(preferencias.flujoAltoContraste.first())

        preferencias.guardarAltoContraste(false)
        assertFalse(preferencias.flujoAltoContraste.first())
    }

    // Verifica que la escala tipográfica persista y se acote correctamente
    @Test
    fun guardarEscalaTextoPersisteYAcotaValores() = runBlocking {
        preferencias.guardarEscalaTexto(1.5f)
        assertEquals(1.5f, preferencias.flujoEscalaTexto.first(), 0.001f)

        preferencias.guardarEscalaTexto(0.25f)
        assertEquals(1.0f, preferencias.flujoEscalaTexto.first(), 0.001f)

        preferencias.guardarEscalaTexto(3.0f)
        assertEquals(2.0f, preferencias.flujoEscalaTexto.first(), 0.001f)
    }

    // Verifica que la velocidad inicial respete los topes mínimo y máximo
    @Test
    fun guardarVelocidadRespetaLimitesConfigurados() = runBlocking {
        preferencias.guardarVelocidad(0.2f)
        assertEquals(PreferenciasAplicacion.VELOCIDAD_MINIMA, preferencias.flujoVelocidadInicial.first(), 0.001f)

        preferencias.guardarVelocidad(4.0f)
        assertEquals(PreferenciasAplicacion.VELOCIDAD_MAXIMA, preferencias.flujoVelocidadInicial.first(), 0.001f)

        preferencias.guardarVelocidad(PreferenciasAplicacion.VELOCIDAD_POR_DEFECTO)
        assertEquals(1.5f, preferencias.flujoVelocidadInicial.first(), 0.001f)
    }

    // Verifica el guardado y borrado de bienvenida y posición lectora
    @Test
    fun guardarBienvenidaYPosicionLecturaPersistenCorrectamente() = runBlocking {
        preferencias.guardarBienvenidaVista(true)
        assertTrue(preferencias.flujoBienvenidaVista.first())

        preferencias.guardarPosicionLectura("art-42", 7)
        val posicion = preferencias.flujoPosicionLectura.first()
        assertEquals("art-42", posicion.articuloId)
        assertEquals(7, posicion.indiceOracion)

        preferencias.limpiarPosicionLectura()
        val posicionLimpia = preferencias.flujoPosicionLectura.first()
        assertEquals("", posicionLimpia.articuloId)
        assertEquals(0, posicionLimpia.indiceOracion)
    }

    // Verifica persistencia, acotado y restablecimiento de la configuración ocular
    @Test
    fun configuracionOcularPersisteYAcotaTiempoDeFijacionYCalibracion() = runBlocking {
        val inicial = preferencias.flujoConfiguracionOcular.first()
        assertFalse(inicial.activo)
        assertEquals(ConstantesOculares.TIEMPO_FIJACION_DEFECTO_MS, inicial.tiempoFijacionMs)
        assertTrue(inicial.pausaAutomaticaMirada)
        assertTrue(inicial.dobleConfirmacionDelicada)
        assertFalse(preferencias.flujoTutorialOcularVisto.first())

        preferencias.guardarSeguimientoOcularActivo(true)
        // Acota un valor superior al máximo permitido de fijación
        preferencias.guardarTiempoFijacionOcular(950)
        preferencias.guardarPausaAutomaticaMirada(false)
        preferencias.guardarDobleConfirmacionOcular(false)
        preferencias.guardarSensibilidadOcular(1.4f)
        preferencias.guardarTutorialOcularVisto(true)
        preferencias.guardarCalibracionOcular(
            CalibracionOcular(
                minimoX = -0.25f,
                maximoX = 0.25f,
                minimoY = -0.20f,
                maximoY = 0.20f,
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

        // Acota un valor inferior al mínimo permitido de fijación
        preferencias.guardarTiempoFijacionOcular(200)
        assertEquals(
            ConstantesOculares.TIEMPO_FIJACION_MINIMO_MS,
            preferencias.flujoConfiguracionOcular.first().tiempoFijacionMs
        )

        preferencias.restablecerCalibracionOcular()
        assertFalse(preferencias.flujoConfiguracionOcular.first().calibracion.calibrado)
    }
}
