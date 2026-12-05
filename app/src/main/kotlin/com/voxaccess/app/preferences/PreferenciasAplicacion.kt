package com.voxaccess.app.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voxaccess.app.eyetracking.CalibracionOcular
import com.voxaccess.app.eyetracking.ConfiguracionSeguimientoOcular
import com.voxaccess.app.eyetracking.ConstantesOculares
import com.voxaccess.app.ui.theme.ESCALA_TEXTO_MINIMA
import com.voxaccess.app.ui.theme.normalizarEscalaTexto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Instancia delegada de DataStore para guardar preferencias locales
private val Context.almacenPreferencias by preferencesDataStore(name = "voxaccess_prefs")

// Almacena el identificador del artículo y la última oración leída
data class PosicionLecturaGuardada(
    val articuloId: String = "",
    val indiceOracion: Int = 0
)

// Gestiona la lectura y persistencia local de preferencias del usuario
class PreferenciasAplicacion internal constructor(private val almacen: DataStore<Preferences>) {

    // Inicializa el gestor usando el almacén DataStore del contexto
    constructor(contexto: Context) : this(contexto.almacenPreferencias)

    companion object {
        // Límites y valor predeterminado de la velocidad de lectura
        const val VELOCIDAD_POR_DEFECTO = 1.5f
        const val VELOCIDAD_MINIMA = 0.75f
        const val VELOCIDAD_MAXIMA = 2.5f

        // Claves persistentes para voz, accesibilidad visual y posición de lectura
        val CLAVE_VELOCIDAD = floatPreferencesKey("velocidad_inicial")
        val CLAVE_HAPTICO = booleanPreferencesKey("confirmacion_haptica")
        val CLAVE_VOZ_NATURAL = booleanPreferencesKey("voz_natural_activada")
        val CLAVE_NOMBRE_VOZ = stringPreferencesKey("nombre_voz_seleccionada")
        val CLAVE_ESCALA_TEXTO = floatPreferencesKey("escala_texto")
        val CLAVE_ALTO_CONTRASTE = booleanPreferencesKey("alto_contraste")
        val CLAVE_BIENVENIDA_VISTA = booleanPreferencesKey("bienvenida_vista")
        val CLAVE_ULTIMO_ARTICULO_POSICION_ID = stringPreferencesKey("ultimo_articulo_posicion_id")
        val CLAVE_INDICE_ORACION_GUARDADO = intPreferencesKey("indice_oracion_guardado")

        // Claves persistentes para ajustes y calibración del seguimiento ocular
        val CLAVE_OCULAR_ACTIVO = booleanPreferencesKey("seguimiento_ocular_activo")
        val CLAVE_OCULAR_TIEMPO_FIJACION = intPreferencesKey("seguimiento_ocular_tiempo_fijacion_ms")
        val CLAVE_OCULAR_PAUSA_MIRADA = booleanPreferencesKey("seguimiento_ocular_pausa_mirada")
        val CLAVE_OCULAR_DOBLE_CONFIRMACION = booleanPreferencesKey("seguimiento_ocular_doble_confirmacion")
        val CLAVE_OCULAR_SENSIBILIDAD = floatPreferencesKey("seguimiento_ocular_sensibilidad")
        val CLAVE_OCULAR_TUTORIAL_VISTO = booleanPreferencesKey("seguimiento_ocular_tutorial_visto")
        val CLAVE_OCULAR_CALIBRADO = booleanPreferencesKey("seguimiento_ocular_calibrado")
        val CLAVE_OCULAR_CAL_MIN_X = floatPreferencesKey("seguimiento_ocular_cal_min_x")
        val CLAVE_OCULAR_CAL_MAX_X = floatPreferencesKey("seguimiento_ocular_cal_max_x")
        val CLAVE_OCULAR_CAL_MIN_Y = floatPreferencesKey("seguimiento_ocular_cal_min_y")
        val CLAVE_OCULAR_CAL_MAX_Y = floatPreferencesKey("seguimiento_ocular_cal_max_y")
        val CLAVE_OCULAR_CAL_CENTRO_X = floatPreferencesKey("seguimiento_ocular_cal_centro_x")
        val CLAVE_OCULAR_CAL_CENTRO_Y = floatPreferencesKey("seguimiento_ocular_cal_centro_y")
    }

    // Flujo con la velocidad de lectura acotada al rango válido
    val flujoVelocidadInicial: Flow<Float> = almacen.data.map { preferencias ->
        (preferencias[CLAVE_VELOCIDAD] ?: VELOCIDAD_POR_DEFECTO)
            .coerceIn(VELOCIDAD_MINIMA, VELOCIDAD_MAXIMA)
    }

    // Flujo que indica si la retroalimentación háptica está activada
    val flujoHapticoActivo: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_HAPTICO] ?: true
    }

    // Flujo que indica si se priorizan voces de alta calidad
    val flujoVozNaturalActiva: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_VOZ_NATURAL] ?: true
    }

    // Flujo con el identificador de la voz elegida por el usuario
    val flujoVozSeleccionada: Flow<String> = almacen.data.map { preferencias ->
        val voz = preferencias[CLAVE_NOMBRE_VOZ]
        if (voz == null || voz.contains("Lucía", ignoreCase = true)) {
            ""
        } else {
            voz
        }
    }

    // Flujo con la escala tipográfica normalizada
    val flujoEscalaTexto: Flow<Float> = almacen.data.map { preferencias ->
        normalizarEscalaTexto(preferencias[CLAVE_ESCALA_TEXTO] ?: ESCALA_TEXTO_MINIMA)
    }

    // Flujo que indica si el tema de alto contraste está activo
    val flujoAltoContraste: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_ALTO_CONTRASTE] ?: false
    }

    // Flujo que indica si la guía inicial ya fue vista
    val flujoBienvenidaVista: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_BIENVENIDA_VISTA] ?: false
    }

    // Flujo con el último artículo abierto y su índice de oración
    val flujoPosicionLectura: Flow<PosicionLecturaGuardada> = almacen.data.map { preferencias ->
        PosicionLecturaGuardada(
            articuloId = preferencias[CLAVE_ULTIMO_ARTICULO_POSICION_ID] ?: "",
            indiceOracion = (preferencias[CLAVE_INDICE_ORACION_GUARDADO] ?: 0).coerceAtLeast(0)
        )
    }

    // Flujo que indica si el tutorial de seguimiento ocular fue completado
    val flujoTutorialOcularVisto: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_OCULAR_TUTORIAL_VISTO] ?: false
    }

    // Flujo que construye la configuración completa del seguimiento ocular
    val flujoConfiguracionOcular: Flow<ConfiguracionSeguimientoOcular> = almacen.data.map { preferencias ->
        val calibrado = preferencias[CLAVE_OCULAR_CALIBRADO] ?: false
        val calibracion = if (calibrado) {
            CalibracionOcular(
                minimoX = preferencias[CLAVE_OCULAR_CAL_MIN_X] ?: CalibracionOcular.POR_DEFECTO.minimoX,
                maximoX = preferencias[CLAVE_OCULAR_CAL_MAX_X] ?: CalibracionOcular.POR_DEFECTO.maximoX,
                minimoY = preferencias[CLAVE_OCULAR_CAL_MIN_Y] ?: CalibracionOcular.POR_DEFECTO.minimoY,
                maximoY = preferencias[CLAVE_OCULAR_CAL_MAX_Y] ?: CalibracionOcular.POR_DEFECTO.maximoY,
                centroX = preferencias[CLAVE_OCULAR_CAL_CENTRO_X] ?: 0f,
                centroY = preferencias[CLAVE_OCULAR_CAL_CENTRO_Y] ?: 0f,
                calibrado = true
            )
        } else {
            CalibracionOcular.POR_DEFECTO
        }
        ConfiguracionSeguimientoOcular(
            activo = preferencias[CLAVE_OCULAR_ACTIVO] ?: false,
            tiempoFijacionMs = ConstantesOculares.normalizarTiempoFijacion(
                preferencias[CLAVE_OCULAR_TIEMPO_FIJACION] ?: ConstantesOculares.TIEMPO_FIJACION_DEFECTO_MS
            ),
            pausaAutomaticaMirada = preferencias[CLAVE_OCULAR_PAUSA_MIRADA] ?: true,
            dobleConfirmacionDelicada = preferencias[CLAVE_OCULAR_DOBLE_CONFIRMACION] ?: true,
            sensibilidad = ConstantesOculares.normalizarSensibilidad(
                preferencias[CLAVE_OCULAR_SENSIBILIDAD] ?: ConstantesOculares.SENSIBILIDAD_DEFECTO
            ),
            calibracion = calibracion
        )
    }

    // Guarda la velocidad de lectura acotada dentro de los límites válidos
    suspend fun guardarVelocidad(velocidad: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_VELOCIDAD] = velocidad.coerceIn(VELOCIDAD_MINIMA, VELOCIDAD_MAXIMA)
        }
    }

    // Guarda la activación o desactivación de la retroalimentación háptica
    suspend fun guardarHapticoActivo(activo: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_HAPTICO] = activo
        }
    }

    // Guarda la preferencia para priorizar voces naturales de alta calidad
    suspend fun guardarVozNaturalActiva(activa: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_VOZ_NATURAL] = activa
        }
    }

    // Guarda el identificador de voz preferida o restablece la predeterminada
    suspend fun guardarVozSeleccionada(nombreVoz: String) {
        almacen.edit { preferencias ->
            if (nombreVoz.isBlank() || nombreVoz.contains("Lucía", ignoreCase = true)) {
                preferencias.remove(CLAVE_NOMBRE_VOZ)
            } else {
                preferencias[CLAVE_NOMBRE_VOZ] = nombreVoz
            }
        }
    }

    // Guarda la escala tipográfica previamente normalizada
    suspend fun guardarEscalaTexto(escala: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_ESCALA_TEXTO] = normalizarEscalaTexto(escala)
        }
    }

    // Guarda la preferencia del modo visual de alto contraste
    suspend fun guardarAltoContraste(activo: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_ALTO_CONTRASTE] = activo
        }
    }

    // Guarda si el usuario ya completó u omitió la bienvenida
    suspend fun guardarBienvenidaVista(vista: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_BIENVENIDA_VISTA] = vista
        }
    }

    // Persiste el artículo actual y la oración donde se detuvo la lectura
    suspend fun guardarPosicionLectura(articuloId: String, indiceOracion: Int) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_ULTIMO_ARTICULO_POSICION_ID] = articuloId
            preferencias[CLAVE_INDICE_ORACION_GUARDADO] = indiceOracion.coerceAtLeast(0)
        }
    }

    // Elimina la posición de lectura guardada del dispositivo
    suspend fun limpiarPosicionLectura() {
        almacen.edit { preferencias ->
            preferencias.remove(CLAVE_ULTIMO_ARTICULO_POSICION_ID)
            preferencias.remove(CLAVE_INDICE_ORACION_GUARDADO)
        }
    }

    // Guarda el estado encendido o apagado del seguimiento ocular
    suspend fun guardarSeguimientoOcularActivo(activo: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_ACTIVO] = activo
        }
    }

    // Guarda el tiempo de fijación ocular normalizado en milisegundos
    suspend fun guardarTiempoFijacionOcular(milisegundos: Int) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_TIEMPO_FIJACION] = ConstantesOculares.normalizarTiempoFijacion(milisegundos)
        }
    }

    // Guarda la preferencia de pausa automática al apartar la vista
    suspend fun guardarPausaAutomaticaMirada(activa: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_PAUSA_MIRADA] = activa
        }
    }

    // Guarda la activación de doble confirmación en acciones delicadas
    suspend fun guardarDobleConfirmacionOcular(activa: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_DOBLE_CONFIRMACION] = activa
        }
    }

    // Guarda la sensibilidad del puntero ocular acotada al rango válido
    suspend fun guardarSensibilidadOcular(sensibilidad: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_SENSIBILIDAD] = ConstantesOculares.normalizarSensibilidad(sensibilidad)
        }
    }

    // Guarda si el usuario ya revisó el tutorial del seguimiento ocular
    suspend fun guardarTutorialOcularVisto(visto: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_TUTORIAL_VISTO] = visto
        }
    }

    // Persiste los parámetros obtenidos durante la calibración de cinco puntos
    suspend fun guardarCalibracionOcular(calibracion: CalibracionOcular) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_CALIBRADO] = calibracion.calibrado
            preferencias[CLAVE_OCULAR_CAL_MIN_X] = calibracion.minimoX
            preferencias[CLAVE_OCULAR_CAL_MAX_X] = calibracion.maximoX
            preferencias[CLAVE_OCULAR_CAL_MIN_Y] = calibracion.minimoY
            preferencias[CLAVE_OCULAR_CAL_MAX_Y] = calibracion.maximoY
            preferencias[CLAVE_OCULAR_CAL_CENTRO_X] = calibracion.centroX
            preferencias[CLAVE_OCULAR_CAL_CENTRO_Y] = calibracion.centroY
        }
    }

    // Elimina la calibración personalizada y vuelve a los valores predeterminados
    suspend fun restablecerCalibracionOcular() {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_CALIBRADO] = false
            preferencias.remove(CLAVE_OCULAR_CAL_MIN_X)
            preferencias.remove(CLAVE_OCULAR_CAL_MAX_X)
            preferencias.remove(CLAVE_OCULAR_CAL_MIN_Y)
            preferencias.remove(CLAVE_OCULAR_CAL_MAX_Y)
            preferencias.remove(CLAVE_OCULAR_CAL_CENTRO_X)
            preferencias.remove(CLAVE_OCULAR_CAL_CENTRO_Y)
        }
    }
}
