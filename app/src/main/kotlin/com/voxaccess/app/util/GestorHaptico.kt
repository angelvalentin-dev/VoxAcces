package com.voxaccess.app.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.accessibility.AccessibilityManager

// Gestor de retroalimentación háptica para botones y gestos
class GestorHaptico(contexto: Context) {

    private val gestorAccesibilidad: AccessibilityManager? =
        contexto.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager

    private val vibrador: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val gestorVibrador = contexto.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        gestorVibrador?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        contexto.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    @Volatile
    var habilitado: Boolean = true

    private fun talkBackActivo(): Boolean {
        val am = gestorAccesibilidad ?: return false
        return am.isEnabled && am.isTouchExplorationEnabled
    }

    private fun puedeVibrar(suprimirConTalkBack: Boolean): Boolean {
        if (!habilitado || vibrador == null || !vibrador.hasVibrator()) return false
        // Evitar doble vibración cuando la exploración táctil de TalkBack ya proporciona háptico
        if (suprimirConTalkBack && talkBackActivo()) return false
        return true
    }

    fun vibrarToqueLigero() {
        if (!puedeVibrar(suprimirConTalkBack = true)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrador?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            @Suppress("DEPRECATION")
            vibrador?.vibrate(35)
        }
    }

    fun vibrarCambioOracion() {
        if (!puedeVibrar(suprimirConTalkBack = true)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrador?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            @Suppress("DEPRECATION")
            vibrador?.vibrate(20)
        }
    }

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
