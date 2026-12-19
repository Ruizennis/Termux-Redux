package com.termux.redux

import android.content.Context
import android.net.LocalServerSocket
import android.os.Process
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object ReduxDebSocketServer {
    private const val SOCKET_NAME = "com.reduxD.debpatch"
    private val started = AtomicBoolean(false)

    @JvmStatic
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        runCatching {
            ReduxDebPatcher.applyStagedEtc(appCtx)
            ReduxDebPatcher.ensureAptHook(appCtx)
        }
        thread(isDaemon = true, name = "ReduxDebPatcherSocket") {
            runCatching {
                LocalServerSocket(SOCKET_NAME).use { server ->
                    while (true) {
                        val client = server.accept()
                        thread(isDaemon = true) {
                            client.use { s ->
                                if (s.peerCredentials.uid != Process.myUid()) return@use
                                val out = s.outputStream.bufferedWriter()
                                s.inputStream.bufferedReader().forEachLine { path ->
                                    val trimmed = path.trim()
                                    if (trimmed.isNotEmpty()) {
                                        val res = ReduxDebPatcher.patchDeb(appCtx, File(trimmed))
                                        out.write(if (res.isSuccess) "OK\n" else "ERR ${res.exceptionOrNull()?.message}\n")
                                        out.flush()
                                    }
                                }
                            }
                        }
                    }
                }
            }.onFailure { started.set(false) }
        }
    }
}
