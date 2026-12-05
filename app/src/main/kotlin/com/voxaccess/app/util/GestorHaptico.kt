package com.voxaccess.app.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.accessibility.AccessibilityManager

// Gestiona la retroalimentación háptica para botones, navegación y confirmaciones
class GestorHaptico(contexto: Context) {

    // Servicio de accesibilidad para detectar exploración táctil activa
    private val gestorAccesibilidad: AccessibilityManager? =
        contexto.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager

    // Servicio de vibración compatible con versiones recientes y anteriores de Android
    private val vibrador: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val gestorVibrador = contexto.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        gestorVibrador?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        contexto.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    // Indica si el usuario mantiene activa la retroalimentación háptica
    @Volatile
    var habilitado: Boolean = true

    // Comprueba si la exploración táctil de TalkBack está habilitada
    private fun talkBackActivo(): Boolean {
        val gestor = gestorAccesibilidad ?: return false
        return gestor.isEnabled && gestor.isTouchExplorationEnabled
    }

    // Evalúa si corresponde emitir vibración respetando preferencias y TalkBack
    private fun puedeVibrar(suprimirConTalkBack: Boolean): Boolean {
        if (!habilitado || vibrador == null || !vibrador.hasVibrator()) return false
        // Evita vibración duplicada cuando TalkBack ya emite respuesta táctil
        if (suprimirConTalkBack && talkBackActivo()) return false
        return true
    }

    // Emite una vibración corta al pulsar un botón estándar
    fun vibrarToqueLigero() {
        if (!puedeVibrar(suprimirConTalkBack = true)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrador?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            @Suppress("DEPRECATION")
            vibrador?.vibrate(35)
        }
    }

    // Emite un pulso breve al avanzar o retroceder de oración
    fun vibrarCambioOracion() {
        if (!puedeVibrar(suprimirConTalkBack = true)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrador?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            @Suppress("DEPRECATION")
            vibrador?.vibrate(20)
        }
    }

    // Emite una vibración intensa para avisos y confirmaciones delicadas
    fun vibrarConfirmacionFuerte() {
        if (!puedeVibrar(suprimirConTalkBack = false)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrador?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        } else {
            @Suppress("DEPRECATION")
            vibrador?.vibrate(70)
        }
    }
}
