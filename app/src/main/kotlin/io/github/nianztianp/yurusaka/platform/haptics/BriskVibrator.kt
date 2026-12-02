package io.github.nianztianp.yurusaka.platform.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.core.route.walk.BriskBuzz
import javax.inject.Inject
import javax.inject.Singleton

/** Vibration cues of 快走. An interface so that tests can fake it. */
interface BriskVibrator {
    fun vibrate(buzz: BriskBuzz)
}

/** [VibratorManager] (minSdk 33); a device without a vibrator, or a failure, is silently ignored. */
@Singleton
class AndroidBriskVibrator @Inject constructor(@ApplicationContext private val context: Context) : BriskVibrator {
    override fun vibrate(buzz: BriskBuzz) {
        try {
            val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(VibrationEffect.createWaveform(buzz.pattern, -1))
        } catch (_: RuntimeException) {
            // A cue is a convenience: never crash the walk because of it.
        }
    }
}

/** Monotonic clock for the 快走 timer (`SystemClock.elapsedRealtime()`), never the wall clock. */
fun interface ElapsedClock {
    fun nowMs(): Long
}

@Singleton
class SystemElapsedClock @Inject constructor() : ElapsedClock {
    override fun nowMs(): Long = android.os.SystemClock.elapsedRealtime()
}
