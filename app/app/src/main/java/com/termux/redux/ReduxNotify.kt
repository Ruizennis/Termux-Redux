package com.termux.redux

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.termux.R
import com.termux.app.TermuxActivity
import com.termux.shared.termux.TermuxConstants
import com.termux.terminal.TerminalEmulator
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

object ReduxNotify {
    private const val CH_DEFAULT = "redux_cli_notifications"
    private const val CH_HIGH = "redux_cli_high"
    private const val CH_LOW = "redux_cli_low"
    private val nextId = AtomicInteger(9000)

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        ensureChannels(app)
        ensureCliScript()
        TerminalEmulator.sNotificationHandler = TerminalEmulator.NotificationHandler { title, body ->
            show(app, title, body)
        }
    }

    private fun ensureChannels(app: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CH_DEFAULT) == null) {
                nm.createNotificationChannel(NotificationChannel(CH_DEFAULT, "Terminal Notifications", NotificationManager.IMPORTANCE_DEFAULT))
            }
            if (nm.getNotificationChannel(CH_HIGH) == null) {
                nm.createNotificationChannel(NotificationChannel(CH_HIGH, "Terminal Alerts (High)", NotificationManager.IMPORTANCE_HIGH))
            }
            if (nm.getNotificationChannel(CH_LOW) == null) {
                nm.createNotificationChannel(NotificationChannel(CH_LOW, "Terminal Notifications (Silent)", NotificationManager.IMPORTANCE_LOW))
            }
        }
    }

    private fun ensureCliScript() {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        if (!File(prefix, "bin/bash").exists()) return
        val script = File(prefix, "bin/redux-notify")
        runCatching {
            script.writeText("""#!$prefix/bin/sh
# Usage: redux-notify [-p low|default|high] [-s subtext] [-i tag] [-q] [title] body
PRIO="default"; SUB=""; TAG=""
while [ "${'$'}#" -gt 0 ]; do
    case "${'$'}1" in
        -p) PRIO="${'$'}2"; shift 2 ;;
        -s) SUB="${'$'}2"; shift 2 ;;
        -i) TAG="${'$'}2"; shift 2 ;;
        -h|--help) echo "Usage: redux-notify [-p low|default|high] [-s subtext] [-i tag] [-q] [title] body"; exit 0 ;;
        -q) PRIO="low"; shift ;;
        --) shift; break ;;
        -*) shift ;;
        *) break ;;
    esac
done
if [ "${'$'}#" -ge 2 ]; then
    TITLE="${'$'}1"; shift; BODY="${'$'}*"
else
    TITLE="Redux"; BODY="${'$'}*"
fi
printf '\033]777;notify;%s;p=%s|s=%s|t=%s|%s\007' "${'$'}TITLE" "${'$'}PRIO" "${'$'}SUB" "${'$'}TAG" "${'$'}BODY"
""")
            script.setExecutable(true, false)
        }
    }

    fun show(app: Context, title: String, rawBody: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        var prio = "default"
        var sub = ""
        var tag = ""
        var body = rawBody
        if (rawBody.startsWith("p=") && rawBody.contains("|")) {
            val parts = rawBody.split("|", limit = 4)
            if (parts.size == 4) {
                prio = parts[0].removePrefix("p=")
                sub = parts[1].removePrefix("s=")
                tag = parts[2].removePrefix("t=")
                body = parts[3]
            }
        }
        val channel = when (prio) {
            "high" -> CH_HIGH
            "low" -> CH_LOW
            else -> CH_DEFAULT
        }
        val openIntent = Intent(app, TermuxActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            app, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_service_notification)
            .setContentTitle(title.ifBlank { "Terminal" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setGroup("redux_cli")
            .setAutoCancel(true)
        if (sub.isNotBlank()) builder.setSubText(sub)
        if (prio == "low") builder.setSilent(true)
        val id = if (tag.isNotBlank()) 9500 + (tag.hashCode() and 0x0FFF) else nextId.incrementAndGet()
        runCatching { NotificationManagerCompat.from(app).notify(id, builder.build()) }
    }
}
