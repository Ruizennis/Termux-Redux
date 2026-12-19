package com.termux.redux

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.termux.R
import com.termux.shared.termux.TermuxConstants
import com.termux.terminal.TerminalEmulator
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

object ReduxNotify {
    private const val CHANNEL_ID = "redux_cli_notifications"
    private val nextId = AtomicInteger(9000)

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        ensureChannel(app)
        ensureCliScript()
        TerminalEmulator.sNotificationHandler = TerminalEmulator.NotificationHandler { title, body ->
            show(app, title, body)
        }
    }

    private fun ensureChannel(app: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Terminal Notifications", NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = "Notifications sent via OSC 9, OSC 777, or redux-notify" }
                )
            }
        }
    }

    private fun ensureCliScript() {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        if (!File(prefix, "bin/bash").exists()) return
        val script = File(prefix, "bin/redux-notify")
        if (!script.exists()) {
            runCatching {
                script.writeText("""#!$prefix/bin/sh
# Usage: redux-notify "Title" "Body"  (or: redux-notify "Body")
if [ "$#" -ge 2 ]; then
    TITLE="$1"; shift; BODY="$*"
else
    TITLE="Redux"; BODY="$*"
fi
printf '\033]777;notify;%s;%s\007' "${'$'}TITLE" "${'$'}BODY"
""")
                script.setExecutable(true, false)
            }
        }
    }

    fun show(app: Context, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val notif = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_service_notification)
            .setContentTitle(title.ifBlank { "Redux" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(nextId.incrementAndGet(), notif) }
    }
}
