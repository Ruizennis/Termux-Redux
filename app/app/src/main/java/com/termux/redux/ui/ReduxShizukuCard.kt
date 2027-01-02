package com.termux.redux.ui

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

private val SHIZUKU_PACKAGES = listOf(
    "com.hamondev.shevery",
    "moe.shizuku.privileged.api",
)

private fun defaultShizukuSourceDir(): String =
    File(TermuxConstants.TERMUX_FILES_DIR_PATH, ".redux/tmp/shizuku").absolutePath

private fun extractRishFromInstalledShizuku(context: Context): Triple<String, String, ByteArray>? {
    for (pkg in SHIZUKU_PACKAGES) {
        val appInfo = runCatching {
            context.packageManager.getApplicationInfo(pkg, 0)
        }.getOrNull() ?: continue
        val apkPath = appInfo.sourceDir ?: continue
        val found = runCatching {
            ZipFile(apkPath).use { zip ->
                val rishEntry = zip.getEntry("assets/rish") ?: return@use null
                val dexEntry = zip.getEntry("assets/rish_shizuku.dex") ?: return@use null
                val rishText = zip.getInputStream(rishEntry).bufferedReader().use { it.readText() }
                val dexBytes = zip.getInputStream(dexEntry).use { it.readBytes() }
                Triple(pkg, rishText, dexBytes)
            }
        }.getOrNull()
        if (found != null) return found
    }
    return null
}

private fun resolveTreeUriToPath(uri: Uri): String? {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    val parts = docId.split(":", limit = 2)
    if (parts.isEmpty()) return null
    return when (parts[0]) {
        "primary" -> {
            val base = Environment.getExternalStorageDirectory().absolutePath
            if (parts.size == 2 && parts[1].isNotEmpty()) "$base/${parts[1]}" else base
        }
        "home" -> {
            val base = TermuxConstants.TERMUX_HOME_DIR_PATH
            if (parts.size == 2 && parts[1].isNotEmpty()) "$base/${parts[1]}" else base
        }
        else -> null
    }
}

private fun rishBinFile(): File = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/rish")
private fun rishDexFile(): File = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/rish_shizuku.dex")

@Composable
fun ReduxShizukuCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceDir by remember { mutableStateOf(defaultShizukuSourceDir()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var rishInstalled by remember {
        mutableStateOf(rishBinFile().exists() && rishDexFile().exists())
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val resolved = resolveTreeUriToPath(uri)
            if (resolved != null) {
                sourceDir = resolved
                status = "Selected folder: $resolved"
            } else {
                Toast.makeText(context, "Could not resolve folder path; edit manually", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ReduxCard(
        title = "Shizuku & rish",
    ) {
        Text(
            "Install Shizuku's rish helper into \$PREFIX/bin with PKG replaced by ${context.packageName}. Automatically extracts from the installed Shizuku app if files aren't in the source folder.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Step 1: Source folder (optional fallback)
        Text(
            "1. Source folder (optional)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = sourceDir,
                onValueChange = { sourceDir = it },
                label = { Text("Folder with rish & rish_shizuku.dex") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(
                onClick = { folderPicker.launch(null) },
                enabled = !busy,
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick folder")
            }
        }

        // Step 2: Install rish
        Text(
            "2. Install helper",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    status = "Installing rish..."
                    val pkg = context.packageName
                    val dirPath = sourceDir.trim()
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val srcDir = File(dirPath)
                                val srcRish = File(srcDir, "rish")
                                val srcDex = File(srcDir, "rish_shizuku.dex")
                                val binDir = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin").apply { mkdirs() }
                                val dstRish = rishBinFile()
                                val dstDex = rishDexFile()

                                val sourceLabel = if (srcRish.exists() && srcDex.exists()) {
                                    dstRish.writeText(srcRish.readText().replace("PKG", pkg))
                                    srcDex.copyTo(dstDex, overwrite = true)
                                    // Clear default tmp dir after installing from it
                                    if (srcDir.canonicalPath == File(defaultShizukuSourceDir()).canonicalPath) {
                                        runCatching { srcDir.deleteRecursively() }
                                        runCatching {
                                            val tmp = srcDir.parentFile
                                            if (tmp != null && tmp.exists() && tmp.list()?.isEmpty() == true) tmp.delete()
                                        }
                                    }
                                    dirPath
                                } else {
                                    val extracted = extractRishFromInstalledShizuku(context)
                                        ?: error("Shizuku/Shevery app not installed and rish/rish_shizuku.dex not found in $dirPath")
                                    dstRish.writeText(extracted.second.replace("PKG", pkg))
                                    dstDex.writeBytes(extracted.third)
                                    "installed app (${extracted.first})"
                                }

                                ProcessBuilder("chmod", "700", dstRish.absolutePath).start().waitFor()
                                ProcessBuilder("chmod", "400", dstDex.absolutePath).start().waitFor()

                                "Installed to ${binDir.absolutePath} from $sourceLabel (PKG -> $pkg)"
                            }
                        }
                        busy = false
                        result.onSuccess { msg ->
                            rishInstalled = true
                            status = msg
                            Toast.makeText(context, "rish installed", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            status = "Install failed: ${err.message}"
                            Toast.makeText(context, "Install failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (rishInstalled) "Reinstall rish" else "Install rish")
            }
            if (rishInstalled) {
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = { Text("Installed") },
                    leadingIcon = {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Step 3: Phantom Process Killer fix (Android 12+)
        Text(
            "3. Phantom Process Killer fix (Android 12+)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
        Text(
            "Applies system-wide Android flags via rish to prevent background child processes from being killed. Undo this before uninstalling the app if you want Android defaults restored.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = {
                    if (busy) return@FilledTonalButton
                    busy = true
                    status = "Applying Phantom Process Killer fix via rish..."
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val rish = rishBinFile()
                                if (!rish.exists()) error("rish not installed yet")
                                val cmd = listOf(
                                    "/system/bin/device_config set_sync_disabled_for_tests persistent",
                                    "/system/bin/device_config put activity_manager max_phantom_processes 2147483647",
                                    "settings put global settings_enable_monitor_phantom_procs false",
                                ).joinToString(" && ")
                                val proc = ProcessBuilder(rish.absolutePath, "-c", cmd)
                                    .redirectErrorStream(true)
                                    .start()
                                val out = proc.inputStream.bufferedReader().readText().trim()
                                val exit = proc.waitFor()
                                if (exit != 0) {
                                    error("rish exited with $exit${if (out.isNotEmpty()) ": $out" else ""}")
                                }
                                "Phantom Process Killer disabled system-wide via rish"
                            }
                        }
                        busy = false
                        result.onSuccess { msg ->
                            status = msg
                            Toast.makeText(context, "Phantom Process Killer fixed", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            status = "Fix failed: ${err.message}"
                            Toast.makeText(context, "Fix failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !busy && rishInstalled,
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fix")
            }
            OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    busy = true
                    status = "Restoring Android Phantom Process Killer defaults..."
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val rish = rishBinFile()
                                if (!rish.exists()) error("rish not installed yet")
                                val cmd = listOf(
                                    "/system/bin/device_config delete activity_manager max_phantom_processes",
                                    "/system/bin/device_config set_sync_disabled_for_tests none",
                                    "settings put global settings_enable_monitor_phantom_procs true",
                                ).joinToString(" && ")
                                val proc = ProcessBuilder(rish.absolutePath, "-c", cmd)
                                    .redirectErrorStream(true)
                                    .start()
                                val out = proc.inputStream.bufferedReader().readText().trim()
                                val exit = proc.waitFor()
                                if (exit != 0) {
                                    error("rish exited with $exit${if (out.isNotEmpty()) ": $out" else ""}")
                                }
                                "Restored Android Phantom Process Killer defaults"
                            }
                        }
                        busy = false
                        result.onSuccess { msg ->
                            status = msg
                            Toast.makeText(context, "Defaults restored", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            status = "Undo failed: ${err.message}"
                            Toast.makeText(context, "Undo failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !busy && rishInstalled,
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Undo fix")
            }
        }

        if (status != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    status.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
    }
}
