package com.termux.redux

import android.content.Context
import com.termux.shared.termux.TermuxConstants
import java.io.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object ReduxDebPatcher {
    /** Moves usr/etc/{apt,termux} staged during setup into usr/etc once bootstrap finishes. */
    fun applyStagedEtc(ctx: Context) {
        val filesDir = File(TermuxConstants.TERMUX_FILES_DIR_PATH)
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        if (!File(prefix, "bin/bash").exists()) return
        val staged = File(filesDir, ".redux_staged_etc")
        if (!staged.exists()) return
        runCatching {
            staged.listFiles()?.forEach { sub ->
                val dest = File(prefix, "etc/${sub.name}")
                dest.deleteRecursively()
                sub.copyRecursively(dest, overwrite = true)
            }
            staged.deleteRecursively()
            appendLog(ctx, setupLogFile(ctx), "Applied staged usr/etc configs after bootstrap.")
        }
    }

    private val OLD_PKG = "/data/data/com.termux".encodeToByteArray()
    private val NEW_PKG = "/data/data/com.reduxD".encodeToByteArray()
    private val AR_MAGIC = "!<arch>\n".encodeToByteArray()

    fun logDir(ctx: Context): File = File(ctx.cacheDir, "redux_logs").apply { mkdirs() }
    fun setupLogFile(ctx: Context): File = File(logDir(ctx), "setup.log")
    fun debLogFile(ctx: Context): File = File(logDir(ctx), "deb-patch.log")

    fun appendLog(ctx: Context, file: File, line: String, isDeb: Boolean = false) {
        ReduxPrefs.load(ctx)
        if (ReduxPrefs.disableAllLogs) return
        if (isDeb && !ReduxPrefs.logDebPatches) return
        runCatching {
            val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            file.appendText("[$ts] $line\n")
        }
    }

    fun clearLogs(ctx: Context) {
        runCatching { logDir(ctx).listFiles()?.forEach { it.delete() } }
    }

    /** Installs an apt DPkg::Pre-Install-Pkgs hook that survives dpkg upgrades. */
    fun ensureAptHook(ctx: Context) {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        if (!File(prefix, "bin/dpkg").exists() || !File(prefix, "bin/bash").exists()) return
        val hookScript = File(prefix, "bin/redux-deb-hook")
        hookScript.parentFile?.mkdirs()
        hookScript.writeText("""#!$prefix/bin/sh
while IFS= read -r deb; do
    [ -f "${'$'}deb" ] || continue
    if [ -x "$prefix/bin/nc" ]; then
        printf '%s\n' "${'$'}deb" | $prefix/bin/nc -U -w 5 @com.reduxD.debpatch >/dev/null 2>&1 || true
    elif [ -x "$prefix/bin/python3" ]; then
        $prefix/bin/python3 -c 'import socket,sys;s=socket.socket(socket.AF_UNIX);s.connect("\0com.reduxD.debpatch");s.sendall((sys.argv[1]+"\n").encode());s.recv(64);s.close()' "${'$'}deb" >/dev/null 2>&1 || true
    fi
done
exit 0
""")
        hookScript.setExecutable(true, false)
        val conf = File(prefix, "etc/apt/apt.conf.d/99-redux-patch")
        conf.parentFile?.mkdirs()
        conf.writeText("DPkg::Pre-Install-Pkgs { \"${hookScript.absolutePath}\"; };\n")
    }

    /** Patches /data/data/com.termux -> /data/data/com.reduxD inside a .deb (ar archive). */
    fun patchDeb(ctx: Context, debFile: File): Result<Int> = runCatching {
        if (!debFile.exists() || !debFile.isFile) return@runCatching 0
        val tmp = File(debFile.parentFile ?: ctx.cacheDir, ".${debFile.name}.reduxtmp")
        var totalHits = 0
        FileInputStream(debFile).buffered().use { inp ->
            val magic = ByteArray(8)
            if (readFully(inp, magic) < 8 || !magic.contentEquals(AR_MAGIC)) {
                throw IOException("Not a valid ar/.deb file")
            }
            FileOutputStream(tmp).buffered().use { out ->
                out.write(AR_MAGIC)
                val hdr = ByteArray(60)
                while (readFully(inp, hdr) == 60) {
                    val name = String(hdr, 0, 16, Charsets.US_ASCII).trim().trimEnd('/')
                    val size = String(hdr, 48, 10, Charsets.US_ASCII).trim().toLongOrNull() ?: 0L
                    val payload = ByteArray(size.toInt())
                    if (size > 0) readFully(inp, payload)
                    if (size % 2L == 1L) inp.read()
                    val outBytes = if (name.startsWith("control.tar") || name.startsWith("data.tar")) {
                        val (patched, hits) = patchTarMember(name, payload)
                        totalHits += hits
                        patched
                    } else payload
                    val newHdr = hdr.copyOf()
                    val szStr = outBytes.size.toString().padEnd(10, ' ').encodeToByteArray()
                    szStr.copyInto(newHdr, 48, 0, 10)
                    out.write(newHdr)
                    out.write(outBytes)
                    if (outBytes.size % 2 == 1) out.write('\n'.code)
                }
            }
        }
        if (totalHits > 0) {
            if (!tmp.renameTo(debFile)) {
                tmp.copyTo(debFile, overwrite = true)
                tmp.delete()
            }
            appendLog(ctx, debLogFile(ctx), "PATCHED ${debFile.name}: $totalHits hit(s)", isDeb = true)
        } else {
            tmp.delete()
            appendLog(ctx, debLogFile(ctx), "OK ${debFile.name}: 0 hits", isDeb = true)
        }
        totalHits
    }.onFailure {
        appendLog(ctx, debLogFile(ctx), "FAIL ${debFile.name}: ${it.message}", isDeb = true)
    }

    private fun readFully(inp: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = inp.read(buf, off, buf.size - off)
            if (n <= 0) break
            off += n
        }
        return off
    }

    private fun patchTarMember(name: String, payload: ByteArray): Pair<ByteArray, Int> {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        val raw = when {
            name.endsWith(".gz") -> GZIPInputStream(ByteArrayInputStream(payload)).use { it.readBytes() }
            name.endsWith(".xz") -> runTool(listOf("$prefix/bin/xz", "-dc"), payload)
            name.endsWith(".zst") -> runTool(listOf("$prefix/bin/zstd", "-dcq"), payload)
            name.endsWith(".tar") -> payload
            else -> return payload to 0
        }
        val hits = replaceInPlace(raw)
        if (hits == 0) return payload to 0
        val out = when {
            name.endsWith(".gz") -> ByteArrayOutputStream().also { baos ->
                GZIPOutputStream(baos).use { it.write(raw) }
            }.toByteArray()
            name.endsWith(".xz") -> runTool(listOf("$prefix/bin/xz", "-1", "-c"), raw)
            name.endsWith(".zst") -> runTool(listOf("$prefix/bin/zstd", "-1", "-cq"), raw)
            else -> raw
        }
        return out to hits
    }

    private fun replaceInPlace(buf: ByteArray): Int {
        var hits = 0
        var i = 0
        val limit = buf.size - OLD_PKG.size
        while (i <= limit) {
            var match = true
            for (j in OLD_PKG.indices) {
                if (buf[i + j] != OLD_PKG[j]) { match = false; break }
            }
            if (match) {
                NEW_PKG.copyInto(buf, i)
                hits++
                i += OLD_PKG.size
            } else i++
        }
        return hits
    }

    private fun runTool(cmd: List<String>, input: ByteArray): ByteArray {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        val pb = ProcessBuilder(cmd)
        pb.environment().apply {
            put("PREFIX", prefix)
            put("LD_LIBRARY_PATH", "$prefix/lib")
            put("PATH", "$prefix/bin:/system/bin")
            put("TMPDIR", "$prefix/tmp")
        }
        val proc = pb.start()
        val errBuf = ByteArrayOutputStream()
        val stdinThread = Thread {
            runCatching { proc.outputStream.use { it.write(input) } }
        }.apply { isDaemon = true; start() }
        val errThread = Thread {
            runCatching { proc.errorStream.copyTo(errBuf) }
        }.apply { isDaemon = true; start() }
        val out = proc.inputStream.readBytes()
        val finished = proc.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            throw IOException("Timed out running ${cmd.first()}")
        }
        stdinThread.join(1000)
        errThread.join(1000)
        if (proc.exitValue() != 0) {
            val err = errBuf.toString(Charsets.UTF_8.name()).trim()
            throw IOException("${cmd.first()} exited ${proc.exitValue()}: $err")
        }
        return out
    }
}
