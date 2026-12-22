package com.ace.aurora

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/** Download progress and finished-file alerts in the status bar. */
object DownloadNotify {
    private const val CHANNEL = "aurora_downloads"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL) == null) {
                    val ch = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
                    ch.description = "Download progress and finished files"
                    nm.createNotificationChannel(ch)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun base(ctx: Context, title: String, text: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
    }

    private fun post(ctx: Context, id: Int, b: NotificationCompat.Builder) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(id, b.build())
        } catch (_: Throwable) {
        }
    }

    fun progress(ctx: Context, id: Int, name: String, pct: Int) {
        try {
            val b = base(ctx, "Downloading $name", if (pct >= 0) "$pct%" else "Starting\u2026")
            if (pct >= 0) b.setProgress(100, pct.coerceIn(0, 100), false) else b.setProgress(0, 0, true)
            b.setOngoing(true)
            post(ctx, id, b)
        } catch (_: Throwable) {
        }
    }

    fun done(ctx: Context, id: Int, name: String, path: String, uriString: String = "", mime: String = "") {
        try {
            val b = base(ctx, "Download complete", "$name saved to $path")
            b.setProgress(0, 0, false)
            b.setAutoCancel(true)
            val openIntent = if (uriString.isNotBlank()) Downloads.viewIntent(ctx, uriString, mime, name) else null
            if (openIntent != null) {
                try {
                    val open = PendingIntent.getActivity(
                        ctx,
                        id + 7,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    b.setContentIntent(open)
                } catch (_: Throwable) {
                }
            }
            post(ctx, id, b)
        } catch (_: Throwable) {
        }
    }

    fun failed(ctx: Context, id: Int, name: String) {
        try {
            val b = base(ctx, "Download failed", name)
            b.setProgress(0, 0, false)
            post(ctx, id, b)
        } catch (_: Throwable) {
        }
    }
}
