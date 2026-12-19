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
            tmp.renameTo(debFile)
        } else {
            tmp.delete()
        }
        appendLog(ctx, debLogFile(ctx), "${debFile.name}: patched $totalHits occurrence(s)", isDeb = true)
        totalHits
    }.onFailure {
        appendLog(ctx, debLogFile(ctx), "ERROR ${debFile.name}: ${it.message}", isDeb = true)
    }

    private fun patchTarMember(name: String, compressed: ByteArray): Pair<ByteArray, Int> {
        val raw = when {
            name.endsWith(".gz") -> decompressCmd(compressed, "gzip", "-dc") ?: GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
            name.endsWith(".xz") -> decompressCmd(compressed, "xz", "-dc") ?: throw IOException("xz missing for $name")
            name.endsWith(".zst") -> decompressCmd(compressed, "zstd", "-dc") ?: throw IOException("zstd missing for $name")
            else -> compressed
        }
        val hits = patchTarBytes(raw)
        if (hits == 0) return compressed to 0
        val out = when {
            name.endsWith(".gz") -> ByteArrayOutputStream().also { baos -> GZIPOutputStream(baos).use { it.write(raw) } }.toByteArray()
            name.endsWith(".xz") -> compressCmd(raw, "xz", "-c", "-1") ?: throw IOException("xz compress failed")
            name.endsWith(".zst") -> compressCmd(raw, "zstd", "-c", "-1") ?: throw IOException("zstd compress failed")
            else -> raw
        }
        return out to hits
    }

    private fun patchTarBytes(tar: ByteArray): Int {
        var pos = 0; var hits = 0
        while (pos + 512 <= tar.size) {
            if ((pos until pos + 512).all { tar[it] == 0.toByte() }) break
            val sizeStr = String(tar, pos + 124, 12, Charsets.US_ASCII).trim('\u0000', ' ')
            val size = sizeStr.toLongOrNull(8) ?: 0L
            val hHits = replaceInRange(tar, pos, 100) + replaceInRange(tar, pos + 157, 100) + replaceInRange(tar, pos + 345, 155)
            if (hHits > 0) {
                hits += hHits
                recalcTarChecksum(tar, pos)
            }
            val dataStart = pos + 512
            val dataEnd = (dataStart + size.toInt()).coerceAtMost(tar.size)
            hits += replaceInRange(tar, dataStart, dataEnd - dataStart)
            val padded = ((size + 511L) / 512L) * 512L
            pos = dataStart + padded.toInt()
        }
        return hits
    }

    private fun replaceInRange(buf: ByteArray, start: Int, len: Int): Int {
        var hits = 0; val end = start + len - OLD_PKG.size
        var i = start
        while (i <= end) {
            var ok = true
            for (j in OLD_PKG.indices) if (buf[i + j] != OLD_PKG[j]) { ok = false; break }
            if (ok) { NEW_PKG.copyInto(buf, i); hits++; i += OLD_PKG.size } else i++
        }
        return hits
    }

    private fun recalcTarChecksum(tar: ByteArray, off: Int) {
        for (i in 148 until 156) tar[off + i] = ' '.code.toByte()
        var sum = 0L
        for (i in 0 until 512) sum += (tar[off + i].toInt() and 0xFF)
        val oct = java.lang.Long.toOctalString(sum).padStart(6, '0')
        for (i in 0 until 6) tar[off + 148 + i] = oct[i].code.toByte()
        tar[off + 154] = 0; tar[off + 155] = ' '.code.toByte()
    }

    private fun runTool(input: ByteArray, vararg cmd: String): ByteArray? = runCatching {
        val bin = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/${cmd[0]}")
        if (!bin.exists()) return null
        val pb = ProcessBuilder(listOf(bin.absolutePath) + cmd.drop(1))
        pb.environment()["LD_LIBRARY_PATH"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/lib"
        val p = pb.start()
        p.outputStream.use { it.write(input) }
        val out = p.inputStream.readBytes()
        if (p.waitFor() == 0) out else null
    }.getOrNull()

    private fun decompressCmd(data: ByteArray, bin: String, flag: String) = runTool(data, bin, flag)
    private fun compressCmd(data: ByteArray, bin: String, vararg flags: String) = runTool(data, bin, *flags)

    private fun readFully(inp: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = inp.read(buf, off, buf.size - off)
            if (n <= 0) break
            off += n
        }
        return off
    }
}
