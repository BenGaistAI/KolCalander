package com.ben.kolcalendar.ui.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf

/** Strong, unmistakable vibration on every button press. */
class Haptics(context: Context) {

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    fun strongTap() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val amplitude = if (v.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = VibrationEffect.createOneShot(PRESS_MS, amplitude)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // "Accessibility" usage is not muted when the user turns off touch vibration.
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ACCESSIBILITY))
        } else {
            v.vibrate(effect)
        }
    }

    private companion object {
        const val PRESS_MS = 150L
    }
}

/** Lets every big button vibrate without each screen having to pass Haptics down. */
val LocalHaptics = staticCompositionLocalOf<Haptics?> { null }
