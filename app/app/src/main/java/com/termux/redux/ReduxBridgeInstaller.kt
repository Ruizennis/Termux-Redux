package com.termux.redux

import android.content.Context
import android.system.Os
import com.termux.shared.termux.TermuxConstants
import java.io.File

object ReduxBridgeInstaller {
    private val REDUX_CMDS = listOf(
        "redux-open", "redux-share", "redux-clip",
        "redux-toast", "redux-vibrate", "redux-dialog"
    )
    private val TERMUX_ALIASES = listOf(
        "termux-open", "termux-share", "termux-clipboard-get",
        "termux-clipboard-set", "termux-toast", "termux-vibrate", "termux-dialog"
    )

    fun install(ctx: Context) {
        val bin = File(ctx.applicationInfo.nativeLibraryDir, "libredux_bridge.so")
        if (!bin.exists()) return
        val prefix = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH)
        if (!File(prefix, "bin/login").exists()) return

        val binDir = File(prefix, "bin").apply { mkdirs() }
        val localBinDir = File(prefix, "local/bin").apply { mkdirs() }
        REDUX_CMDS.forEach { link(bin, File(binDir, it)) }
        TERMUX_ALIASES.forEach { link(bin, File(localBinDir, it)) }

        val openUrl = File(localBinDir, "termux-open-url")
        runCatching {
            val txt = "#!/bin/sh\nexec redux-open \"\$@\"\n"
            if (!openUrl.exists() || openUrl.readText() != txt) { openUrl.writeText(txt); openUrl.setExecutable(true, false) }
        }
        val notifyBin = File(binDir, "redux-notify")
        if (notifyBin.exists()) {
            val tNotif = File(localBinDir, "termux-notification")
            runCatching {
                val txt = "#!/bin/sh\nexec redux-notify \"\$@\"\n"
                if (!tNotif.exists() || tNotif.readText() != txt) { tNotif.writeText(txt); tNotif.setExecutable(true, false) }
            }
        }
        val profileD = File(prefix, "etc/profile.d").apply { mkdirs() }
        val sh = File(profileD, "redux-local-bin.sh")
        val content = "case \":\$PATH:\" in *:\$PREFIX/local/bin:*) ;; *) export PATH=\"\$PREFIX/local/bin:\$PATH\" ;; esac\n"
        runCatching { if (!sh.exists() || sh.readText() != content) sh.writeText(content) }
    }

    private fun link(target: File, dst: File) {
        runCatching {
            if (dst.exists() || runCatching { Os.lstat(dst.absolutePath); true }.getOrDefault(false)) {
                val cur = runCatching { Os.readlink(dst.absolutePath) }.getOrNull()
                if (cur == target.absolutePath) return
                dst.delete()
            }
            Os.symlink(target.absolutePath, dst.absolutePath)
        }
    }
}
