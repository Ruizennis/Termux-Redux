package com.termux.redux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.io.File

class ReduxBridgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val method = intent.getStringExtra("method") ?: return
        val replyPath = intent.getStringExtra("reply")
        val extras = Bundle().apply {
            intent.getStringExtra("target")?.let { putString("target", it) }
            intent.getStringExtra("cwd")?.let { putString("cwd", it) }
            intent.getStringExtra("mime")?.let { putString("mime", it) }
            intent.getStringExtra("text")?.let { putString("text", it) }
            intent.getStringExtra("file")?.let { putString("file", it) }
            intent.getStringExtra("ms")?.let { putString("ms", it) }
            intent.getStringExtra("mode")?.let { putString("mode", it) }
            intent.getStringExtra("title")?.let { putString("title", it) }
            intent.getStringExtra("hint")?.let { putString("hint", it) }
            if (intent.hasExtra("short")) putBoolean("short", intent.getBooleanExtra("short", false))
        }
        val pending = goAsync()
        Thread {
            try {
                val res = ReduxBridgeProvider.dispatch(context.applicationContext, method, extras)
                if (!replyPath.isNullOrEmpty()) {
                    val ok = res.getBoolean("ok", true)
                    val out = res.getString("out").orEmpty()
                    val err = res.getString("err").orEmpty()
                    val f = File(replyPath)
                    val tmp = File("$replyPath.tmp")
                    tmp.writeText("${if (ok) "1" else "0"}\n${if (ok) out else err}")
                    tmp.renameTo(f)
                }
            } catch (t: Throwable) {
                if (!replyPath.isNullOrEmpty()) {
                    runCatching {
                        val tmp = File("$replyPath.tmp")
                        tmp.writeText("0\n${t.message ?: t.javaClass.simpleName}")
                        tmp.renameTo(File(replyPath))
                    }
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
