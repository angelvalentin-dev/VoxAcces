package com.voxaccess.app.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voxaccess.app.ui.theme.ESCALA_TEXTO_MINIMA
import com.voxaccess.app.ui.theme.normalizarEscalaTexto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.almacenPreferencias by preferencesDataStore(name = "voxaccess_prefs")

// Gestión de preferencias del usuario con DataStore
class PreferenciasApp internal constructor(private val almacen: DataStore<Preferences>) {

    constructor(contexto: Context) : this(contexto.almacenPreferencias)

    companion object {
        val CLAVE_VELOCIDAD = floatPreferencesKey("velocidad_inicial")
        val CLAVE_HAPTICO = booleanPreferencesKey("confirmacion_haptica")
        val CLAVE_VOZ_NATURAL = booleanPreferencesKey("voz_natural_activada")
        val CLAVE_NOMBRE_VOZ = stringPreferencesKey("nombre_voz_seleccionada")
        val CLAVE_ESCALA_TEXTO = floatPreferencesKey("escala_texto")
        val CLAVE_ALTO_CONTRASTE = booleanPreferencesKey("alto_contraste")
    }

    val flujoVelocidadInicial: Flow<Float> = almacen.data.map { preferencias ->
        preferencias[CLAVE_VELOCIDAD] ?: 1.5f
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

    suspend fun guardarVelocidad(velocidad: Float) {
        almacen.edit { preferencias ->
            preferencias[CLAVE_VELOCIDAD] = velocidad.coerceIn(0.75f, 2.5f)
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
}
