package io.github.nianztianp.yurusaka.service

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 快走 pocket mode (issue #7, `docs/BRISK_WALK.md`): a foreground service of type `location` that keeps the process in the
 * foreground while [BriskRunner] runs a walk, so that location fixes, the 1 s ticker and the cues go on with the screen off. It
 * owns no logic: the ongoing notification ([BriskNotifications], updated from [BriskRunner.brisk]), a partial wake lock for the
 * ticker, and the notification actions, which call the runner ([handle]). Started by [AndroidBriskForeground] while the app is in
 * front and stopped by the runner when the walk ends.
 *
 * Without the notification permission the service still runs (Android allows it; the notification is just not shown). When the
 * promotion is refused (`ForegroundServiceStartNotAllowedException`, or a `SecurityException` without location permission) the
 * service stops and the runner shows a hint; the walk continues in the app.
 */
@AndroidEntryPoint
class BriskWalkService : Service() {
    @Inject lateinit var runner: BriskRunner

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var promoted = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var shownText: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_START) {
            if (runner.running.value == null || !promote()) {
                stopSelf()
                return START_NOT_STICKY
            }
        } else {
            handle(runner, action)
        }
        // The walk ended (終了 here, or a stale notification action): nothing to keep in the foreground.
        if (runner.running.value == null) stopSelf()
        return START_NOT_STICKY
    }

    private fun promote(): Boolean {
        if (promoted) return true
        BriskNotifications.ensureChannel(this)
        try {
            ServiceCompat.startForeground(
                this, BriskNotifications.NOTIFICATION_ID, BriskNotifications.build(this, runner.brisk.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (_: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (an IllegalStateException): the app was no longer in front.
            runner.onForegroundFailed()
            return false
        } catch (_: SecurityException) {
            // Location permission revoked between the tap and here.
            runner.onForegroundFailed()
            return false
        }
        promoted = true
        acquireWakeLock()
        scope.launch {
            runner.brisk.collect { ui ->
                if (ui == null) return@collect
                val text = BriskNotifications.text(this@BriskWalkService, ui)
                if (text == shownText) return@collect
                shownText = text
                try {
                    getSystemService(NotificationManager::class.java)
                        ?.notify(BriskNotifications.NOTIFICATION_ID, BriskNotifications.build(this@BriskWalkService, ui))
                } catch (_: RuntimeException) {
                    // No notification permission on some builds: the walk does not depend on it.
                }
            }
        }
        return true
    }

    /** The 1 s ticker must keep ticking with the screen off (interval cues while standing still, no fixes). Bounded. */
    private fun acquireWakeLock() {
        try {
            wakeLock = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
                ?.apply {
                    setReferenceCounted(false)
                    acquire(WAKE_LOCK_MAX_MS)
                }
        } catch (_: RuntimeException) {
            wakeLock = null
        }
    }

    override fun onDestroy() {
        scope.cancel()
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: RuntimeException) {
        }
        wakeLock = null
        if (promoted) ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        promoted = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "io.github.nianztianp.yurusaka.brisk.START"
        const val ACTION_PAUSE = "io.github.nianztianp.yurusaka.brisk.PAUSE"
        const val ACTION_RESUME = "io.github.nianztianp.yurusaka.brisk.RESUME"
        const val ACTION_STOP = "io.github.nianztianp.yurusaka.brisk.STOP"

        private const val WAKE_LOCK_TAG = "yurusaka:brisk"

        /** Longer than any sensible walk; the lock is released when the walk ends anyway. */
        private const val WAKE_LOCK_MAX_MS = 4 * 60 * 60_000L

        /** The notification actions: 一時停止 / 再開 / 終了. Anything else is ignored. */
        fun handle(runner: BriskRunner, action: String?) {
            when (action) {
                ACTION_PAUSE -> runner.pause()
                ACTION_RESUME -> runner.resume()
                ACTION_STOP -> runner.stopFromNotification()
            }
        }
    }
}
