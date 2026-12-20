package com.termux.redux.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.termux.redux.ReduxPrefs
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

private const val EXPORT_CMD_HOME =
    """apt-mark showmanual 2>/dev/null | sort > ~/pkg-list.txt && (command -v pip >/dev/null && pip freeze > ~/pip-list.txt 2>/dev/null || true) && (cd /data/data/com.termux/files && find home usr/etc/apt usr/etc/termux \( -path home/.cache -o -path home/.gradle -o -path home/.npm -o -path home/termux-redux-backup.tar.gz \) -prune -o ! -type s ! -type p -print0) | tar -C /data/data/com.termux/files --no-recursion --null -T - --checkpoint=200 --checkpoint-action=echo="Archived %u blocks..." -czf ~/termux-redux-backup.tar.gz && ls -lh ~/termux-redux-backup.tar.gz"""

private const val EXPORT_CMD_FULL =
    "(command -v pip >/dev/null && pip freeze > ~/pip-list.txt 2>/dev/null || true) && tar --exclude='home/storage' --exclude='home/.cache' --exclude='home/.gradle' --exclude='*.tar.gz' -czf ~/termux-redux-backup.tar.gz -C /data/data/com.termux/files home usr/bin usr/etc usr/local"

@Composable
fun ReduxSetupScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var includePrefix by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var importedCount by remember { mutableIntStateOf(0) }
    var hasPkgList by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var confirmCountdown by remember { mutableIntStateOf(0) }

    val exportCmd = if (includePrefix) EXPORT_CMD_FULL else EXPORT_CMD_HOME

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && !importing) {
            pendingImportUri = uri
            confirmCountdown = 2
        }
    }

    LaunchedEffect(pendingImportUri) {
        if (pendingImportUri != null) {
            confirmCountdown = 2
            while (confirmCountdown > 0) {
                delay(1000)
                confirmCountdown--
            }
        }
    }

    if (pendingImportUri != null) {
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text("Replace terminal data?") },
            text = { Text("This deletes home/, usr/etc/apt/, and usr/etc/termux/ (keeps bootstrap usr/bin intact), then imports your backup.") },
            dismissButton = { TextButton(onClick = { pendingImportUri = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    enabled = confirmCountdown == 0,
                    onClick = {
                        val uri = pendingImportUri ?: return@Button
                        pendingImportUri = null
                        importing = true
            statusText = "Importing archive..."
            importedCount = 0
            scope.launch {
                val result = importTarGz(context, uri) { count, path ->
                    importedCount = count
                    statusText = "Extracted $count files ($path)"
                }
                importing = false
                statusText = result
                hasPkgList = File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt").exists()
                ReduxPrefs.save(context) { putBoolean("setup_completed", true) }
                        }
                    }
                ) {
                    Text(if (confirmCountdown > 0) "Wipe & import ($confirmCountdown)" else "Wipe & import")
                }
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Icon(
                imageVector = Icons.Rounded.PhonelinkSetup,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = "Set up Termux Redux",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Copy everything from another Termux app (including hidden dotfiles and nested folders), or skip to start fresh.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Step 1 card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Step 1 · Export from old Termux",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include usr/bin, usr/etc, usr/local", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Rewrites /data/data/com.termux paths on import", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = includePrefix, onCheckedChange = { includePrefix = it })
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = exportCmd,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Termux export command", exportCmd))
                            Toast.makeText(context, "Export command copied", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy export command")
                    }
                }
            }

            // Step 2 card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Step 2 · Import backup (.tar.gz)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Button(
                        onClick = { picker.launch(arrayOf("application/gzip", "application/x-gzip", "application/octet-stream", "*/*")) },
                        enabled = !importing,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (importing) "Importing..." else "Select backup archive", fontWeight = FontWeight.SemiBold)
                    }
                    if (importing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (statusText.isNotEmpty()) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (hasPkgList) {
                        ReduxPkgInstallerCard()
                        val reinstallCmd = "pkg install -y \$(cat ~/pkg-list.txt)"
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Redux reinstall packages", reinstallCmd))
                                Toast.makeText(context, "Reinstall command copied", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Copy reinstall command")
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        ReduxPrefs.save(context) { putBoolean("setup_completed", true) }
                        onDone()
                    }
                ) {
                    Text("Skip setup")
                }
                Button(
                    onClick = {
                        ReduxPrefs.save(context) { putBoolean("setup_completed", true) }
                        onDone()
                    },
                    enabled = !importing,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(if (importedCount > 0) "Open terminal" else "Continue")
                }
            }
        }
    }
}

private suspend fun importTarGz(
    context: Context,
    uri: Uri,
    onProgress: (Int, String) -> Unit,
): String = withContext(Dispatchers.IO) {
    val filesRoot = File(TermuxConstants.TERMUX_FILES_DIR_PATH)
    val oldBytes = "/data/data/com.termux".encodeToByteArray()
    val newBytes = "/data/data/${context.packageName}".encodeToByteArray()
    val canExactPatch = oldBytes.size == newBytes.size
    var count = 0

    runCatching {
        context.contentResolver.openInputStream(uri)?.use { raw ->
            GZIPInputStream(BufferedInputStream(raw, 262144), 262144).use { tar ->
                val header = ByteArray(512)
                var pendingLongName: String? = null
                var pendingLongLink: String? = null
                while (true) {
                    val read = readFully(tar, header)
                    if (read < 512) break
                    if (header.all { it == 0.toByte() }) break

                    val name = extractString(header, 0, 100)
                    val prefix = extractString(header, 345, 155)
                    val fullName = pendingLongName ?: if (prefix.isNotEmpty()) "$prefix/$name" else name
                    pendingLongName = null
                    val modeStr = extractString(header, 100, 8)
                    val mode = modeStr.trim().toIntOrNull(8) ?: 0b110_100_100
                    val sizeStr = extractString(header, 124, 12)
                    val size = sizeStr.trim().toLongOrNull(8) ?: 0L
                    val typeFlag = header[156].toInt().toChar()
                    if (typeFlag == 'L' || typeFlag == 'K') {
                        val buf = ByteArray(size.toInt())
                        if (size > 0) readFully(tar, buf)
                        val text = buf.toString(Charsets.UTF_8).trimEnd('\u0000', '\n')
                        if (typeFlag == 'L') pendingLongName = text else pendingLongLink = text
                        val pad = ((512 - (size % 512)) % 512)
                        if (pad > 0) skipFully(tar, pad)
                        continue
                    }

                    val cleanPath = fullName.removePrefix("./").removePrefix("/")
                    val target = File(filesRoot, cleanPath)
                    val safe = target.canonicalPath.startsWith(filesRoot.canonicalPath)

                    if (safe && typeFlag == '2') {
                        val rawLink = pendingLongLink ?: extractString(header, 157, 100)
                        pendingLongLink = null
                        val fixedLink = rawLink.replace("/data/data/com.termux", "/data/data/${context.packageName}")
                        target.parentFile?.mkdirs()
                        if (target.exists() || runCatching { Os.lstat(target.absolutePath) }.isSuccess) target.delete()
                        runCatching { Os.symlink(fixedLink, target.absolutePath) }
                        count++
                    } else if (safe && typeFlag == '5') {
                        target.mkdirs()
                    } else if (safe && (typeFlag == '0' || typeFlag == '\u0000') && !target.isDirectory) {
                        target.parentFile?.mkdirs()
                        val data = ByteArray(size.toInt())
                        if (size > 0) readFully(tar, data)
                        val outData = if (canExactPatch) replaceBytes(data, oldBytes, newBytes) else data
                        FileOutputStream(target).use { it.write(outData) }
                        target.setReadable(true, (mode and 0x004) == 0)
                        target.setWritable(true, true)
                        if ((mode and 0x049) != 0) target.setExecutable(true, false)
                        count++
                        if (count % 25 == 0 || count == 1) {
                            withContext(Dispatchers.Main) { onProgress(count, cleanPath.takeLast(32)) }
                        }
                    } else if (size > 0) {
                        skipFully(tar, size)
                    }

                    val padding = ((512 - (size % 512)) % 512)
                    if (padding > 0) skipFully(tar, padding)
                }
            }
        } ?: return@withContext "Could not open selected archive."
        "Done! Imported $count files into Termux Redux."
    }.getOrElse { "Import failed: ${it.message}" }
}

private fun extractString(buf: ByteArray, offset: Int, len: Int): String {
    var end = offset
    val max = offset + len
    while (end < max && buf[end] != 0.toByte()) end++
    return String(buf, offset, end - offset, Charsets.UTF_8)
}

private fun readFully(ins: InputStream, buf: ByteArray): Int {
    var total = 0
    while (total < buf.size) {
        val n = ins.read(buf, total, buf.size - total)
        if (n < 0) break
        total += n
    }
    return total
}

private fun skipFully(ins: InputStream, count: Long) {
    var rem = count
    while (rem > 0) {
        val skipped = ins.skip(rem)
        if (skipped <= 0) {
            if (ins.read() < 0) break
            rem--
        } else {
            rem -= skipped
        }
    }
}

private fun replaceBytes(src: ByteArray, oldB: ByteArray, newB: ByteArray): ByteArray {
    if (src.size < oldB.size) return src
    var i = 0
    while (i <= src.size - oldB.size) {
        var match = true
        for (j in oldB.indices) {
            if (src[i + j] != oldB[j]) { match = false; break }
        }
        if (match) {
            System.arraycopy(newB, 0, src, i, newB.size)
            i += oldB.size
        } else {
            i++
        }
    }
    return src
}
