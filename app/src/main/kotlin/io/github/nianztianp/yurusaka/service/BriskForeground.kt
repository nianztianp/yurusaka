package io.github.nianztianp.yurusaka.service

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the process in the foreground while a 快走 runs ([BriskWalkService]). An interface so that tests can see the calls. */
interface BriskForeground {
    /** Starts the service; false when Android does not allow it now (the walk then runs in the app only). Never throws. */
    fun start(): Boolean

    /** Stops the service (no-op when it is not running). */
    fun stop()
}

/**
 * Starts [BriskWalkService] with a plain `startService` while the app is in front (a 快走 is started by a tap), and the service
 * promotes itself with `startForeground(…, FOREGROUND_SERVICE_TYPE_LOCATION)`. Not `startForegroundService`: that one makes a
 * failed promotion a crash (the 5 s contract), while here a refusal only means "in the app only". A start from the background
 * (`BackgroundServiceStartNotAllowedException`, an `IllegalStateException`) or a `SecurityException` returns false.
 */
@Singleton
class AndroidBriskForeground @Inject constructor(@ApplicationContext private val context: Context) : BriskForeground {
    override fun start(): Boolean = try {
        context.startService(Intent(context, BriskWalkService::class.java).setAction(BriskWalkService.ACTION_START)) != null
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }

    override fun stop() {
        try {
            context.stopService(Intent(context, BriskWalkService::class.java))
        } catch (_: RuntimeException) {
            // Nothing to stop.
        }
    }
}
