package com.voxaccess.app.eyetracking

import android.media.AudioManager
import android.media.ToneGenerator

// Emite tonos sonoros breves para retroalimentación del seguimiento ocular
class GestorSonidoOcular {

    // Instancia diferida del generador de tonos del sistema
    @Volatile
    private var generador: ToneGenerator? = null

    // Obtiene o inicializa el generador de tonos con volumen moderado
    private fun obtenerGenerador(): ToneGenerator? {
        val actual = generador
        if (actual != null) return actual
        return runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55).also { generador = it }
        }.getOrNull()
    }

    // Reproduce un tono corto al seleccionar un control por fijación
    fun reproducirSeleccion() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
        }
    }

    // Reproduce un aviso sonoro cuando se solicita doble confirmación
    fun reproducirAvisoDobleConfirmacion() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_PROMPT, 180)
        }
    }

    // Reproduce un tono afirmativo cuando se confirma una acción delicada
    fun reproducirConfirmacionAceptada() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_ACK, 120)
        }
    }

    // Reproduce un tono negativo cuando se cancela una acción pendiente
    fun reproducirConfirmacionCancelada() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_NACK, 120)
        }
    }

    // Reproduce un pulso sonoro al registrar cada punto de calibración
    fun reproducirPuntoCalibracion() {
        runCatching {
            obtenerGenerador()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 90)
        }
    }

    // Libera los recursos nativos del generador de tonos
    fun liberar() {
        runCatching {
            generador?.release()
        }
        generador = null
    }
}
