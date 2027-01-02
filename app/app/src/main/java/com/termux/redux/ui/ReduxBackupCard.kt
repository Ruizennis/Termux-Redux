package com.termux.redux.ui

import android.content.Context
import android.net.Uri
import android.system.Os
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPOutputStream

@Composable
fun ReduxBackupCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var includeHome by remember { mutableStateOf(true) }
    var includePkgList by remember { mutableStateOf(true) }
    var includeConfigs by remember { mutableStateOf(true) }
    var includePrefixBins by remember { mutableStateOf(false) }

    var exporting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var exportJob by remember { mutableStateOf<Job?>(null) }

    val hasSelection = includeHome || includePkgList || includeConfigs || includePrefixBins

    val saver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gzip")
    ) { uri: Uri? ->
        if (uri != null && !exporting) {
            exporting = true
            statusText = "Preparing backup..."
            exportJob = scope.launch {
                try {
                    val result = exportTarGz(
                        context = context,
                        uri = uri,
                        includeHome = includeHome,
                        includePkgList = includePkgList,
                        includeConfigs = includeConfigs,
                        includePrefixBins = includePrefixBins,
                    ) { count, label ->
                        statusText = "Archived $count items ($label)"
                    }
                    exporting = false
                    statusText = result
                } catch (_: CancellationException) {
                    exporting = false
                    statusText = "Backup canceled."
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Create backup (.tar.gz)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        BackupCheckRow("Home directory (~)", "Excludes caches & old backups", includeHome, !exporting) { includeHome = it }
        BackupCheckRow("Package list", "Writes ~/.redux/tmp/pkg-list.txt and pip-list.txt", includePkgList, !exporting) { includePkgList = it }
        BackupCheckRow("APT & Termux configs", "usr/etc/apt and usr/etc/termux", includeConfigs, !exporting) { includeConfigs = it }
        BackupCheckRow("Prefix binaries", "usr/bin and usr/local (larger archive)", includePrefixBins, !exporting) { includePrefixBins = it }

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                saver.launch("termux-redux-backup-$stamp.tar.gz")
            },
            enabled = hasSelection && !exporting,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (exporting) "Creating backup..." else "Create backup", fontWeight = FontWeight.SemiBold)
        }

        if (exporting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = { exportJob?.cancel() },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel")
            }
        }

        if (statusText.isNotEmpty()) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private suspend fun exportTarGz(
    context: Context,
    uri: Uri,
    includeHome: Boolean,
    includePkgList: Boolean,
    includeConfigs: Boolean,
    includePrefixBins: Boolean,
    onProgress: (Int, String) -> Unit,
): String = withContext(Dispatchers.IO) {
    val filesRoot = File(TermuxConstants.TERMUX_FILES_DIR_PATH)
    val homeDir = File(TermuxConstants.TERMUX_HOME_DIR_PATH)
    var count = 0

    runCatching {
        val pkgListBytes: ByteArray? = if (includePkgList) {
            val statusFile = File(filesRoot, "usr/var/lib/dpkg/status")
            if (statusFile.exists()) {
                val pkgs = sortedSetOf<String>()
                var curPkg: String? = null
                var installed = false
                statusFile.forEachLine { line ->
                    when {
                        line.startsWith("Package: ") -> curPkg = line.removePrefix("Package: ").trim()
                        line.startsWith("Status: ") -> installed = line.contains("install ok installed")
                        line.isBlank() -> {
                            if (installed && !curPkg.isNullOrEmpty()) pkgs.add(curPkg!!)
                            curPkg = null
                            installed = false
                        }
                    }
                }
                if (installed && !curPkg.isNullOrEmpty()) pkgs.add(curPkg!!)
                val text = pkgs.joinToString("\n") + if (pkgs.isNotEmpty()) "\n" else ""
                val bytes = text.toByteArray(Charsets.UTF_8)
                runCatching { File(homeDir, ".redux/tmp/pkg-list.txt").apply { parentFile?.mkdirs() }.writeBytes(bytes) }
                bytes
            } else null
        } else null

        val pipListBytes: ByteArray? = if (includePkgList) {
            val pipBin = File(filesRoot, "usr/bin/pip")
            if (pipBin.exists() && pipBin.canExecute()) {
                runCatching {
                    val pb = ProcessBuilder(pipBin.absolutePath, "freeze")
                    val env = pb.environment()
                    env["HOME"] = homeDir.absolutePath
                    env["PREFIX"] = File(filesRoot, "usr").absolutePath
                    env["PATH"] = File(filesRoot, "usr/bin").absolutePath + ":/system/bin"
                    env["LD_LIBRARY_PATH"] = File(filesRoot, "usr/lib").absolutePath
                    pb.redirectErrorStream(false)
                    val proc = pb.start()
                    val text = proc.inputStream.bufferedReader().readText()
                    val exit = proc.waitFor()
                    if (exit == 0 && text.isNotBlank()) {
                        val normalized = if (text.endsWith("\n")) text else text + "\n"
                        val bytes = normalized.toByteArray(Charsets.UTF_8)
                        runCatching { File(homeDir, ".redux/tmp/pip-list.txt").apply { parentFile?.mkdirs() }.writeBytes(bytes) }
                        bytes
                    } else null
                }.getOrNull()
            } else null
        } else null

        val outStream = context.contentResolver.openOutputStream(uri)
            ?: return@withContext "Could not open destination file."

        outStream.use { raw ->
            GZIPOutputStream(BufferedOutputStream(raw, 262144)).use { tar ->
                if (pkgListBytes != null) {
                    writeTarBytes(tar, "home/.redux/tmp/pkg-list.txt", pkgListBytes, 0b110_100_100)
                    count++
                }
                if (pipListBytes != null) {
                    writeTarBytes(tar, "home/.redux/tmp/pip-list.txt", pipListBytes, 0b110_100_100)
                    count++
                }

                val roots = mutableListOf<File>()
                if (includeHome) roots.add(homeDir)
                if (includeConfigs) {
                    roots.add(File(filesRoot, "usr/etc/apt"))
                    roots.add(File(filesRoot, "usr/etc/termux"))
                }
                if (includePrefixBins) {
                    roots.add(File(filesRoot, "usr/bin"))
                    roots.add(File(filesRoot, "usr/local"))
                }

                val buf = ByteArray(65536)
                for (root in roots) {
                    if (!root.exists()) continue
                    count = writeTreeToTar(tar, filesRoot, root, buf, count) { c, rel ->
                        if (c % 25 == 0 || c == 1) {
                            withContext(Dispatchers.Main) { onProgress(c, rel.takeLast(28)) }
                        }
                    }
                    ensureActive()
                }
                // End-of-archive 1024 zero bytes
                tar.write(ByteArray(1024))
            }
        }
        "Backup saved ($count items)."
    }.getOrElse { ce ->
        if (ce is CancellationException) throw ce
        "Backup failed: ${ce.message}"
    }
}

private suspend fun writeTreeToTar(
    tar: OutputStream,
    filesRoot: File,
    entry: File,
    buf: ByteArray,
    startCount: Int,
    onTick: suspend (Int, String) -> Unit,
): Int {
    var count = startCount
    val rel = runCatching { entry.relativeTo(filesRoot).path.replace(File.separatorChar, '/') }.getOrNull() ?: return count
    if (rel == "home/.cache" || rel == "home/.gradle" || rel == "home/.npm" || rel == "home/storage") return count
    if (rel.startsWith("home/") && rel.endsWith(".tar.gz")) return count

    val lst = runCatching { Os.lstat(entry.absolutePath) }.getOrNull() ?: return count
    val isLink = android.system.OsConstants.S_ISLNK(lst.st_mode)
    val isDir = !isLink && android.system.OsConstants.S_ISDIR(lst.st_mode)
    val isReg = !isLink && android.system.OsConstants.S_ISREG(lst.st_mode)
    val mode = lst.st_mode and 0x1FF

    when {
        isLink -> {
            val target = runCatching { Os.readlink(entry.absolutePath) }.getOrNull() ?: return count
            writeTarHeader(tar, rel, 0L, mode, '2', target)
            count++
            onTick(count, rel)
        }
        isDir -> {
            writeTarHeader(tar, if (rel.endsWith("/")) rel else "$rel/", 0L, mode, '5', "")
            val kids = entry.listFiles() ?: return count
            for (k in kids) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                count = writeTreeToTar(tar, filesRoot, k, buf, count, onTick)
            }
        }
        isReg -> {
            val size = entry.length()
            writeTarHeader(tar, rel, size, mode, '0', "")
            FileInputStream(entry).use { fis ->
                var rem = size
                while (rem > 0L) {
                    val n = fis.read(buf, 0, minOf(buf.size.toLong(), rem).toInt())
                    if (n <= 0) break
                    tar.write(buf, 0, n)
                    rem -= n
                }
            }
            val pad = ((512L - (size % 512L)) % 512L).toInt()
            if (pad > 0) tar.write(ByteArray(pad))
            count++
            onTick(count, rel)
        }
    }
    return count
}

private fun writeTarBytes(tar: OutputStream, path: String, data: ByteArray, mode: Int) {
    writeTarHeader(tar, path, data.size.toLong(), mode, '0', "")
    tar.write(data)
    val pad = ((512 - (data.size % 512)) % 512)
    if (pad > 0) tar.write(ByteArray(pad))
}

private fun writeTarHeader(tar: OutputStream, name: String, size: Long, mode: Int, typeFlag: Char, linkName: String) {
    val nameBytes = name.toByteArray(Charsets.UTF_8)
    if (nameBytes.size > 100) {
        val longData = nameBytes + 0.toByte()
        writeRawHeader(tar, "././@LongLink", longData.size.toLong(), 0b110_100_100, 'L', "")
        tar.write(longData)
        val pad = ((512 - (longData.size % 512)) % 512)
        if (pad > 0) tar.write(ByteArray(pad))
    }
    val linkBytes = linkName.toByteArray(Charsets.UTF_8)
    if (typeFlag == '2' && linkBytes.size > 100) {
        val longLink = linkBytes + 0.toByte()
        writeRawHeader(tar, "././@LongLink", longLink.size.toLong(), 0b110_100_100, 'K', "")
        tar.write(longLink)
        val pad = ((512 - (longLink.size % 512)) % 512)
        if (pad > 0) tar.write(ByteArray(pad))
    }
    val shortName = if (nameBytes.size > 100) String(nameBytes, 0, 100, Charsets.UTF_8) else name
    val shortLink = if (linkBytes.size > 100) String(linkBytes, 0, 100, Charsets.UTF_8) else linkName
    writeRawHeader(tar, shortName, size, mode, typeFlag, shortLink)
}

private fun writeRawHeader(tar: OutputStream, name: String, size: Long, mode: Int, typeFlag: Char, linkName: String) {
    val h = ByteArray(512)
    putAscii(h, 0, 100, name)
    putAscii(h, 100, 8, String.format(Locale.US, "%07o", mode and 0x1FF))
    putAscii(h, 108, 8, "0000000")
    putAscii(h, 116, 8, "0000000")
    putAscii(h, 124, 12, String.format(Locale.US, "%011o", size))
    putAscii(h, 136, 12, String.format(Locale.US, "%011o", System.currentTimeMillis() / 1000L))
    for (i in 148 until 156) h[i] = ' '.code.toByte()
    h[156] = typeFlag.code.toByte()
    if (linkName.isNotEmpty()) putAscii(h, 157, 100, linkName)
    putAscii(h, 257, 6, "ustar")
    putAscii(h, 263, 2, "00")
    var sum = 0
    for (b in h) sum += (b.toInt() and 0xFF)
    putAscii(h, 148, 7, String.format(Locale.US, "%06o\u0000", sum))
    h[155] = ' '.code.toByte()
    tar.write(h)
}

private fun putAscii(buf: ByteArray, offset: Int, len: Int, text: String) {
    val b = text.toByteArray(Charsets.UTF_8)
    val n = minOf(b.size, len)
    System.arraycopy(b, 0, buf, offset, n)
}
