package com.local.tiktokunfollower.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.local.tiktokunfollower.R
import com.local.tiktokunfollower.state.AutomationStatus
import com.local.tiktokunfollower.state.UnfollowState
import com.local.tiktokunfollower.ui.MainActivity

class AutomationNotificationHelper(private val context: Context) {

    init {
        ensureChannel()
    }

    fun showOrUpdate(status: AutomationStatus, count: Int, maxLimit: Int) {
        if (status == AutomationStatus.IDLE) {
            dismiss()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val isPaused = status == AutomationStatus.PAUSED
        val title = if (isPaused) {
            "TikTok Unfollower • Paused"
        } else {
            "TikTok Unfollower • Running"
        }

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, AutomationActionReceiver::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getBroadcast(
            context,
            2,
            Intent(context, AutomationActionReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText("Unfollowed $count / $maxLimit accounts")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, if (isPaused) "Resume" else "Pause", pauseResumeIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime.
        }
    }

    fun dismiss() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Automation Status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live progress and controls while TikTok unfollowing is active."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "tiktok_unfollow_status"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_TOGGLE_PAUSE = "com.local.tiktokunfollower.ACTION_TOGGLE_PAUSE"
        const val ACTION_STOP = "com.local.tiktokunfollower.ACTION_STOP"
    }
}

class AutomationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            AutomationNotificationHelper.ACTION_TOGGLE_PAUSE -> UnfollowState.togglePause()
            AutomationNotificationHelper.ACTION_STOP ->
                UnfollowState.stopSession("Stopped from notification.")
        }
    }
}
