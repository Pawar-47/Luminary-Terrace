package com.luminary.app

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.luminary.ui.HapticCue
import kotlin.math.roundToInt

class LuminaryHaptics(context: Context) {

    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun perform(cue: HapticCue, strength: Float) {
        val vibrator = vibrator ?: return
        if (!vibrator.hasVibrator()) return
        val strength01 = strength.coerceIn(0f, 1f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val composition = VibrationEffect.startComposition()
            when (cue) {
                HapticCue.TAP -> {
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        0.25f + 0.35f * strength01,
                        0
                    )
                }

                HapticCue.DETENT -> {
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        0.30f + 0.38f * strength01,
                        0
                    )
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        0.18f + 0.22f * strength01,
                        18
                    )
                }

                HapticCue.THUD -> {
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_THUD,
                        0.35f + 0.45f * strength01,
                        0
                    )
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        0.18f + 0.22f * strength01,
                        22
                    )
                }

                HapticCue.CHIME -> {
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        0.28f + 0.28f * strength01,
                        0
                    )
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        0.30f + 0.30f * strength01,
                        26
                    )
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        0.22f + 0.26f * strength01,
                        26
                    )
                }

                HapticCue.SOLVED -> {
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_THUD,
                        0.48f + 0.35f * strength01,
                        0
                    )
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        0.38f + 0.30f * strength01,
                        34
                    )
                    composition.addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        0.32f + 0.28f * strength01,
                        28
                    )
                }
            }
            vibrator.vibrate(composition.compose())
        } else {
            val duration = when (cue) {
                HapticCue.TAP -> 18L
                HapticCue.DETENT -> 28L
                HapticCue.THUD -> 42L
                HapticCue.CHIME -> 60L
                HapticCue.SOLVED -> 90L
            }
            val amplitude = ((0.25f + 0.75f * strength01) * 255f).roundToInt().coerceIn(1, 255)
            vibrator.vibrate(VibrationEffect.createOneShot(duration, amplitude))
        }
    }
}
