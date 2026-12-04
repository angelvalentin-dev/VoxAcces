package com.voxaccess.app.eyetracking

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Señales sonoras breves y no intrusivas para complementar la retroalimentación visual y háptica
 * del seguimiento ocular (selección por fijación, solicitud de doble confirmación y confirmación).
 */
class GestorSonidoOcular {

    @Volatile
    private var generador: ToneGenerator? = null

    private fun obtenerGenerador(): ToneGenerator? {
        val actual = generador
        if (actual != null) return actual
        return runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55).also { generador = it }
        }.getOrNull()
    }

    fun reproducirSeleccion() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
        }
    }

    fun reproducirAvisoDobleConfirmacion() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_PROMPT, 180)
        }
    }

    fun reproducirConfirmacionAceptada() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_ACK, 120)
        }
    }

    fun reproducirConfirmacionCancelada() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_NACK, 120)
        }
    }

    fun reproducirPuntoCalibracion() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 90)
        }
    }

    fun liberar() {
        runCatching {
            generador?.release()
        }
        generador = null
    }
}
