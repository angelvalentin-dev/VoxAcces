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

private val Context.almacenPreferencias by preferencesDataStore(name = "voxaccess_prefs")

data class PosicionLecturaGuardada(
    val articuloId: String = "",
    val indiceOracion: Int = 0
)

// Gestión de preferencias del usuario con DataStore
class PreferenciasApp internal constructor(private val almacen: DataStore<Preferences>) {

    constructor(contexto: Context) : this(contexto.almacenPreferencias)

    companion object {
        const val VELOCIDAD_POR_DEFECTO = 1.5f
        const val VELOCIDAD_MINIMA = 0.75f
        const val VELOCIDAD_MAXIMA = 2.5f

        val CLAVE_VELOCIDAD = floatPreferencesKey("velocidad_inicial")
        val CLAVE_HAPTICO = booleanPreferencesKey("confirmacion_haptica")
        val CLAVE_VOZ_NATURAL = booleanPreferencesKey("voz_natural_activada")
        val CLAVE_NOMBRE_VOZ = stringPreferencesKey("nombre_voz_seleccionada")
        val CLAVE_ESCALA_TEXTO = floatPreferencesKey("escala_texto")
        val CLAVE_ALTO_CONTRASTE = booleanPreferencesKey("alto_contraste")
        val CLAVE_BIENVENIDA_VISTA = booleanPreferencesKey("bienvenida_vista")
        val CLAVE_ULTIMO_ARTICULO_POSICION_ID = stringPreferencesKey("ultimo_articulo_posicion_id")
        val CLAVE_INDICE_ORACION_GUARDADO = intPreferencesKey("indice_oracion_guardado")

        // Preferencias de seguimiento ocular local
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

    val flujoVelocidadInicial: Flow<Float> = almacen.data.map { preferencias ->
        (preferencias[CLAVE_VELOCIDAD] ?: VELOCIDAD_POR_DEFECTO)
            .coerceIn(VELOCIDAD_MINIMA, VELOCIDAD_MAXIMA)
    }

    val flujoHapticoActivo: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_HAPTICO] ?: true
    }

    val flujoVozNaturalActiva: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_VOZ_NATURAL] ?: true
    }

    val flujoVozSeleccionada: Flow<String> = almacen.data.map { preferencias ->
        val voz = preferencias[CLAVE_NOMBRE_VOZ]
        if (voz == null || voz.contains("Lucía", ignoreCase = true)) {
            ""
        } else {
            voz
        }
    }

    val flujoEscalaTexto: Flow<Float> = almacen.data.map { preferencias ->
        normalizarEscalaTexto(preferencias[CLAVE_ESCALA_TEXTO] ?: ESCALA_TEXTO_MINIMA)
    }

    val flujoAltoContraste: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_ALTO_CONTRASTE] ?: false
    }

    val flujoBienvenidaVista: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_BIENVENIDA_VISTA] ?: false
    }

    val flujoPosicionLectura: Flow<PosicionLecturaGuardada> = almacen.data.map { preferencias ->
        PosicionLecturaGuardada(
            articuloId = preferencias[CLAVE_ULTIMO_ARTICULO_POSICION_ID] ?: "",
            indiceOracion = (preferencias[CLAVE_INDICE_ORACION_GUARDADO] ?: 0).coerceAtLeast(0)
        )
    }

    val flujoTutorialOcularVisto: Flow<Boolean> = almacen.data.map { preferencias ->
        preferencias[CLAVE_OCULAR_TUTORIAL_VISTO] ?: false
    }

    val flujoConfiguracionOcular: Flow<ConfiguracionSeguimientoOcular> = almacen.data.map { p ->
        val calibrado = p[CLAVE_OCULAR_CALIBRADO] ?: false
        val calibracion = if (calibrado) {
            CalibracionOcular(
                minX = p[CLAVE_OCULAR_CAL_MIN_X] ?: CalibracionOcular.POR_DEFECTO.minX,
                maxX = p[CLAVE_OCULAR_CAL_MAX_X] ?: CalibracionOcular.POR_DEFECTO.maxX,
                minY = p[CLAVE_OCULAR_CAL_MIN_Y] ?: CalibracionOcular.POR_DEFECTO.minY,
                maxY = p[CLAVE_OCULAR_CAL_MAX_Y] ?: CalibracionOcular.POR_DEFECTO.maxY,
                centroX = p[CLAVE_OCULAR_CAL_CENTRO_X] ?: 0f,
                centroY = p[CLAVE_OCULAR_CAL_CENTRO_Y] ?: 0f,
                calibrado = true
            )
        } else {
            CalibracionOcular.POR_DEFECTO
        }
        ConfiguracionSeguimientoOcular(
            activo = p[CLAVE_OCULAR_ACTIVO] ?: false,
            tiempoFijacionMs = ConstantesOculares.normalizarTiempoFijacion(
                p[CLAVE_OCULAR_TIEMPO_FIJACION] ?: ConstantesOculares.TIEMPO_FIJACION_DEFECTO_MS
            ),
            pausaAutomaticaMirada = p[CLAVE_OCULAR_PAUSA_MIRADA] ?: true,
            dobleConfirmacionDelicada = p[CLAVE_OCULAR_DOBLE_CONFIRMACION] ?: true,
            sensibilidad = ConstantesOculares.normalizarSensibilidad(
                p[CLAVE_OCULAR_SENSIBILIDAD] ?: ConstantesOculares.SENSIBILIDAD_DEFECTO
            ),
            calibracion = calibracion
        )
    }

    suspend fun guardarVelocidad(velocidad: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_VELOCIDAD] = velocidad.coerceIn(VELOCIDAD_MINIMA, VELOCIDAD_MAXIMA)
        }
    }

    suspend fun guardarHapticoActivo(activo: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_HAPTICO] = activo
        }
    }

    suspend fun guardarVozNaturalActiva(activa: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_VOZ_NATURAL] = activa
        }
    }

    suspend fun guardarVozSeleccionada(nombreVoz: String) {
        almacen.edit { preferencias ->
            if (nombreVoz.isBlank() || nombreVoz.contains("Lucía", ignoreCase = true)) {
                preferencias.remove(CLAVE_NOMBRE_VOZ)
            } else {
                preferencias[CLAVE_NOMBRE_VOZ] = nombreVoz
            }
        }
    }

    suspend fun guardarEscalaTexto(escala: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_ESCALA_TEXTO] = normalizarEscalaTexto(escala)
        }
    }

    suspend fun guardarAltoContraste(activo: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_ALTO_CONTRASTE] = activo
        }
    }

    suspend fun guardarBienvenidaVista(vista: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_BIENVENIDA_VISTA] = vista
        }
    }

    suspend fun guardarPosicionLectura(articuloId: String, indiceOracion: Int) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_ULTIMO_ARTICULO_POSICION_ID] = articuloId
            preferencias[CLAVE_INDICE_ORACION_GUARDADO] = indiceOracion.coerceAtLeast(0)
        }
    }

    suspend fun limpiarPosicionLectura() {
        almacen.edit { preferencias ->
            preferencias.remove(CLAVE_ULTIMO_ARTICULO_POSICION_ID)
            preferencias.remove(CLAVE_INDICE_ORACION_GUARDADO)
        }
    }

    suspend fun guardarSeguimientoOcularActivo(activo: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_ACTIVO] = activo
        }
    }

    suspend fun guardarTiempoFijacionOcular(ms: Int) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_TIEMPO_FIJACION] = ConstantesOculares.normalizarTiempoFijacion(ms)
        }
    }

    suspend fun guardarPausaAutomaticaMirada(activa: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_PAUSA_MIRADA] = activa
        }
    }

    suspend fun guardarDobleConfirmacionOcular(activa: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_DOBLE_CONFIRMACION] = activa
        }
    }

    suspend fun guardarSensibilidadOcular(sensibilidad: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_SENSIBILIDAD] = ConstantesOculares.normalizarSensibilidad(sensibilidad)
        }
    }

    suspend fun guardarTutorialOcularVisto(visto: Boolean) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_TUTORIAL_VISTO] = visto
        }
    }

    suspend fun guardarCalibracionOcular(calibracion: CalibracionOcular) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_OCULAR_CALIBRADO] = calibracion.calibrado
            preferencias[CLAVE_OCULAR_CAL_MIN_X] = calibracion.minX
            preferencias[CLAVE_OCULAR_CAL_MAX_X] = calibracion.maxX
            preferencias[CLAVE_OCULAR_CAL_MIN_Y] = calibracion.minY
            preferencias[CLAVE_OCULAR_CAL_MAX_Y] = calibracion.maxY
            preferencias[CLAVE_OCULAR_CAL_CENTRO_X] = calibracion.centroX
            preferencias[CLAVE_OCULAR_CAL_CENTRO_Y] = calibracion.centroY
        }
    }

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
