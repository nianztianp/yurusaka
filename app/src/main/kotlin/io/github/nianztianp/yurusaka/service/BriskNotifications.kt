package io.github.nianztianp.yurusaka.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.nianztianp.yurusaka.MainActivity
import io.github.nianztianp.yurusaka.R
import io.github.nianztianp.yurusaka.core.route.walk.BriskFormat
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskUi
import kotlin.math.abs

/**
 * The ongoing 快走 notification of [BriskWalkService]: title (mode, or 一時停止中), the banner's line as text, actions 一時停止 / 再開
 * and 終了, a tap opens the app. Silent low-importance channel 「快走」; Japanese texts from `strings.xml`.
 */
object BriskNotifications {
    const val CHANNEL_ID = "brisk_walk"
    const val NOTIFICATION_ID = 7001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.brisk_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.brisk_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context, ui: BriskUi?): Notification {
        val title = when {
            ui == null -> context.getString(R.string.brisk_notification_title)
            ui.userPaused -> context.getString(R.string.brisk_notification_title_paused)
            ui.mode == BriskMode.TIME_ATTACK -> context.getString(R.string.brisk_notification_title_mode, context.getString(R.string.brisk_mode_time))
            else -> context.getString(R.string.brisk_notification_title_mode, context.getString(R.string.brisk_mode_interval))
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_brisk_notification)
            .setContentTitle(title)
            .setContentText(ui?.let { text(context, it) })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context))
        if (ui?.userPaused == true) {
            builder.addAction(android.R.drawable.ic_media_play, context.getString(R.string.brisk_action_resume), action(context, BriskWalkService.ACTION_RESUME))
        } else {
            builder.addAction(android.R.drawable.ic_media_pause, context.getString(R.string.brisk_action_pause), action(context, BriskWalkService.ACTION_PAUSE))
        }
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, context.getString(R.string.brisk_action_stop), action(context, BriskWalkService.ACTION_STOP))
        return builder.build()
    }

    /** The banner's line (`BriskLine`) as plain text: 「速く 2:10 · ⏱ 8:12 · 2セット」 / 「⏱ 3:12 · 目標 7:00 · +15秒 先行」. */
    fun text(context: Context, ui: BriskUi): String {
        val elapsed = context.getString(R.string.brisk_elapsed, BriskFormat.clock(ui.elapsedSec))
        if (ui.userPaused) return listOf(elapsed, context.getString(R.string.brisk_paused_user)).joinToString(SEP)
        if (ui.paused) return listOf(elapsed, context.getString(R.string.brisk_paused_no_fix)).joinToString(SEP)
        if (ui.mode == BriskMode.INTERVAL) {
            val phase = context.getString(if (ui.fast) R.string.brisk_fast else R.string.brisk_slow, BriskFormat.clock(ui.phaseRemainingSec))
            return listOfNotNull(phase, elapsed, context.getString(R.string.brisk_sets, ui.sets).takeIf { ui.sets > 0 }).joinToString(SEP)
        }
        val ahead = ui.aheadSec
        val judgement = when {
            ui.onSlope -> context.getString(R.string.brisk_slope)
            ahead == null -> null
            ahead >= 0 -> context.getString(R.string.brisk_ahead, delta(context, ahead))
            else -> context.getString(R.string.brisk_behind, delta(context, ahead))
        }
        return listOfNotNull(elapsed, context.getString(R.string.brisk_target, BriskFormat.clock(ui.targetSec)), judgement).joinToString(SEP)
    }

    private fun delta(context: Context, seconds: Int): String {
        val s = abs(seconds)
        return if (s < 60) context.getString(R.string.brisk_sec, s) else context.getString(R.string.brisk_min_sec, s / 60, s % 60)
    }

    private fun openApp(context: Context): PendingIntent {
        // The launcher intent of the singleTop activity: brings the running task to the front, no share-text handling.
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun action(context: Context, action: String): PendingIntent {
        val intent = Intent(context, BriskWalkService::class.java).setAction(action)
        return PendingIntent.getService(context, action.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private const val SEP = " · "
}
