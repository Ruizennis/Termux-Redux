package com.termux.redux

import android.content.Context
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Bundle
import android.os.Process
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executors

object ReduxBridgeServer {
    @Volatile private var started = false
    private val workers = Executors.newCachedThreadPool()

    fun start(ctx: Context) {
        if (started) return
        val app = ctx.applicationContext
        synchronized(this) {
            if (started) return
            started = true
        }
        Thread({
            runCatching {
                val server = LocalServerSocket("${app.packageName}.bridge")
                while (true) {
                    val sock = server.accept()
                    workers.execute { handle(app, sock) }
                }
            }.onFailure { started = false }
        }, "ReduxBridge").apply { isDaemon = true; start() }
    }

    private fun handle(app: Context, sock: LocalSocket) {
        sock.use {
            if (runCatching { it.peerCredentials.uid }.getOrDefault(-1) != Process.myUid()) return
            val reader = BufferedReader(InputStreamReader(it.inputStream, Charsets.UTF_8))
            var method = ""
            val extras = Bundle()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val eq = line.indexOf('=')
                if (eq <= 0) continue
                val k = line.substring(0, eq)
                val v = line.substring(eq + 1)
                when (k) {
                    "method" -> method = v
                    "short" -> extras.putBoolean("short", v == "true")
                    else -> extras.putString(k, v)
                }
            }
            val res = if (method.isNotEmpty()) {
                ReduxBridgeProvider.dispatch(app, method, extras)
            } else {
                Bundle().apply { putBoolean("ok", false); putString("err", "missing method") }
            }
            val ok = res.getBoolean("ok", true)
            val body = if (ok) res.getString("out").orEmpty() else res.getString("err").orEmpty()
            val payload = "${if (ok) "1" else "0"}\n$body".toByteArray(Charsets.UTF_8)
            runCatching {
                it.outputStream.write(payload)
                it.outputStream.flush()
            }
        }
    }
}
