package com.termux.redux

import android.content.Context
import com.termux.shared.termux.TermuxConstants
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom

object ReduxDebSocketServer {
    @Volatile private var started = false
    @Volatile private var token: String = ""

    fun start(ctx: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        val app = ctx.applicationContext
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        token = bytes.joinToString("") { "%02x".format(it) }

        Thread {
            runCatching {
                val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
                val port = server.localPort
                val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
                if (File(prefix, "bin/bash").exists()) {
                    val cfg = File(prefix, "tmp/.redux_patch")
                    cfg.parentFile?.mkdirs()
                    cfg.writeText("$port $token\n")
                    cfg.setReadable(false, false)
                    cfg.setReadable(true, true)
                    cfg.setWritable(false, false)
                    cfg.setWritable(true, true)
                    ReduxDebPatcher.ensureAptHook(app)
                }
                while (true) {
                    val client = server.accept()
                    Thread {
                        client.use { sock ->
                            sock.soTimeout = 10000
                            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                            val first = reader.readLine() ?: return@use
                            if (first.startsWith("GET ") || first.startsWith("POST ")) {
                                var contentLen = 0
                                while (true) {
                                    val h = reader.readLine() ?: break
                                    if (h.isEmpty()) break
                                    if (h.lowercase().startsWith("content-length:")) {
                                        contentLen = h.substringAfter(":").trim().toIntOrNull() ?: 0
                                    }
                                }
                                val reqTarget = first.split(" ").getOrNull(1).orEmpty()
                                val query = reqTarget.substringAfter("?", "")
                                val params = query.split("&").mapNotNull { kv ->
                                    val i = kv.indexOf('='); if (i <= 0) null
                                    else kv.substring(0, i) to URLDecoder.decode(kv.substring(i + 1), "UTF-8")
                                }.toMap()
                                val tok = params["t"].orEmpty()
                                val okTok = MessageDigest.isEqual(tok.toByteArray(), token.toByteArray())
                                val body = if (contentLen in 1..4096) {
                                    val buf = CharArray(contentLen)
                                    val n = reader.read(buf, 0, contentLen)
                                    if (n > 0) String(buf, 0, n) else ""
                                } else ""
                                val debPath = params["f"] ?: if (body.startsWith("f=")) {
                                    URLDecoder.decode(body.substring(2), "UTF-8")
                                } else body.trim()
                                val out = sock.getOutputStream()
                                if (!okTok || !debPath.endsWith(".deb")) {
                                    out.write("HTTP/1.0 403 Forbidden\r\nContent-Length: 3\r\n\r\nERR".toByteArray())
                                    return@use
                                }
                                val res = ReduxDebPatcher.patchDeb(app, File(debPath))
                                val msg = if (res.isSuccess) "OK" else "FAIL"
                                out.write("HTTP/1.0 200 OK\r\nContent-Length: ${msg.length}\r\n\r\n$msg".toByteArray())
                            }
                        }
                    }.apply { isDaemon = true; start() }
                }
            }.onFailure {
                started = false
                ReduxDebPatcher.appendLog(app, ReduxDebPatcher.debLogFile(app), "SERVER ERR: ${it.message}", isDeb = true)
            }
        }.apply { isDaemon = true; name = "ReduxDebServer"; start() }
    }
}
