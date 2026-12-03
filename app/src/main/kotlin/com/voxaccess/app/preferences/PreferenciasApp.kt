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
}
