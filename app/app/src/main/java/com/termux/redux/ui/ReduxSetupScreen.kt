package com.termux.redux.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.system.Os
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.redux.ReduxPrefs
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

private const val EXPORT_CMD_HOME =
    "FILES=\"\$(dirname \"\$PREFIX\")\"; mkdir -p \"\$FILES/.redux/tmp\" && apt-mark showmanual 2>/dev/null | sort > \"\$FILES/.redux/tmp/pkg-list.txt\" && (command -v pip >/dev/null && pip freeze > \"\$FILES/.redux/tmp/pip-list.txt\" 2>/dev/null || true) && (cd \"\$FILES\" && find .redux/tmp home usr/etc/apt usr/etc/termux \\( -path home/.cache -o -path home/.gradle -o -path home/.npm -o -path home/termux-redux-backup.tar.gz \\) -prune -o ! -type s ! -type p -print0) | tar -C \"\$FILES\" --no-recursion --null -T - --checkpoint=200 --checkpoint-action=echo=\"Archived %u blocks...\" -czf ~/termux-redux-backup.tar.gz && ls -lh ~/termux-redux-backup.tar.gz"

private const val EXPORT_CMD_FULL =
    "FILES=\"\$(dirname \"\$PREFIX\")\"; mkdir -p \"\$FILES/.redux/tmp\" && (command -v pip >/dev/null && pip freeze > \"\$FILES/.redux/tmp/pip-list.txt\" 2>/dev/null || true) && tar --exclude='home/storage' --exclude='home/.cache' --exclude='home/.gradle' --exclude='*.tar.gz' -czf ~/termux-redux-backup.tar.gz -C \"\$FILES\" .redux/tmp home usr/bin usr/etc usr/local"

private val OledBlack = Color(0xFF000000)
private val OledCard = Color(0xFF0B0B0C)
private val Hairline = Color.White.copy(alpha = 0.14f)
private val MutedText = Color.White.copy(alpha = 0.65f)

private enum class WizardStep(val progress: Float) {
    WELCOME(0.33f),
    IMPORT(0.66f),
    FINISH(1.0f),
}

@Composable
fun ReduxSetupScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableStateOf(WizardStep.WELCOME) }
    var includePrefix by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var committing by remember { mutableStateOf(false) }
    var importFinished by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("") }
    var currentPath by remember { mutableStateOf("") }
    var importedCount by remember { mutableIntStateOf(0) }
    var hasPkgList by remember { mutableStateOf(false) }
    var importJob by remember { mutableStateOf<Job?>(null) }

    val exportCmd = if (includePrefix) EXPORT_CMD_FULL else EXPORT_CMD_HOME

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && !importing) {
            importError = null
            importFinished = false
            importing = true
            committing = false
            importedCount = 0
            currentPath = ""
            statusText = "Preparing staging folder..."
            hasPkgList = false
            importJob = scope.launch {
                try {
                    val result = importTarGzStaged(
                        context = context,
                        uri = uri,
                        onProgress = { count, path ->
                            importedCount = count
                            currentPath = path
                            statusText = if (committing) path else "Extracted $count files"
                        },
                        onCommitting = {
                            committing = true
                        },
                        onPkgListFound = {
                            hasPkgList = true
                        },
                    )
                    importing = false
                    committing = false
                    if (result.startsWith("Done")) {
                        importFinished = true
                        statusText = result
                        val filesTmp = File(TermuxConstants.TERMUX_FILES_DIR_PATH, ".redux/tmp/pkg-list.txt")
                        val legacyHomeTmp = File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".redux/tmp/pkg-list.txt")
                        hasPkgList = filesTmp.exists() || legacyHomeTmp.exists() || File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt").exists()
                    } else {
                        importedCount = 0
                        currentPath = ""
                        hasPkgList = false
                        importError = result
                        statusText = result
                    }
                } catch (_: CancellationException) {
                    importing = false
                    committing = false
                    importFinished = false
                    importedCount = 0
                    currentPath = ""
                    hasPkgList = false
                    statusText = "Import canceled. Existing files were not changed."
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = OledBlack,
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(OledBlack)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            LinearProgressIndicator(
                progress = { step.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.14f),
            )

            Spacer(Modifier.height(20.dp))

            when (step) {
                WizardStep.WELCOME ->
                    WelcomeStep(
                        onFresh = { step = WizardStep.FINISH },
                        onMigrate = { step = WizardStep.IMPORT },
                    )

                WizardStep.IMPORT ->
                    ImportStep(
                        importing = importing,
                        committing = committing,
                        importFinished = importFinished,
                        importError = importError,
                        importedCount = importedCount,
                        currentPath = currentPath,
                        statusText = statusText,
                        hasPkgList = hasPkgList,
                        showGuide = showGuide,
                        includePrefix = includePrefix,
                        exportCmd = exportCmd,
                        onToggleGuide = { showGuide = !showGuide },
                        onIncludePrefixChange = { includePrefix = it },
                        onCopyCommand = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Termux export command", exportCmd))
                            Toast.makeText(context, "Export command copied", Toast.LENGTH_SHORT).show()
                        },
                        onPickArchive = {
                            picker.launch(arrayOf("application/gzip", "application/x-gzip", "application/octet-stream", "*/*"))
                        },
                        onCancelImport = { importJob?.cancel() },
                        onBack = {
                            if (!importing) step = WizardStep.WELCOME
                        },
                        onContinue = { step = WizardStep.FINISH },
                    )

                WizardStep.FINISH ->
                    FinishStep(
                        onComplete = {
                            ReduxPrefs.save(context) { putBoolean("setup_completed", true) }
                            onDone()
                        }
                    )
            }
        }
    }
}

@Composable
private fun ColumnScope.WelcomeStep(
    onFresh: () -> Unit,
    onMigrate: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Welcome to Redux",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = "Choose how you want to set up your terminal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
        )

        Spacer(Modifier.height(12.dp))

        ChoiceCard(
            icon = Icons.Rounded.Terminal,
            title = "Fresh Setup",
            subtitle = "Start immediately with a clean bootstrap environment.",
            onClick = onFresh,
        )

        ChoiceCard(
            icon = Icons.Rounded.FolderOpen,
            title = "Move from another Termux",
            subtitle = "Import a .tar.gz backup into a safe staging folder.",
            onClick = onMigrate,
        )
    }
}

@Composable
private fun ChoiceCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = OledCard,
        border = BorderStroke(1.dp, Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MutedText,
            )
        }
    }
}

@Composable
private fun ColumnScope.ImportStep(
    importing: Boolean,
    committing: Boolean,
    importFinished: Boolean,
    importError: String?,
    importedCount: Int,
    currentPath: String,
    statusText: String,
    hasPkgList: Boolean,
    showGuide: Boolean,
    includePrefix: Boolean,
    exportCmd: String,
    onToggleGuide: () -> Unit,
    onIncludePrefixChange: (Boolean) -> Unit,
    onCopyCommand: () -> Unit,
    onPickArchive: () -> Unit,
    onCancelImport: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Import backup",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = "Files are staged safely first and only swapped in once extraction completes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OledCard,
            border = BorderStroke(1.dp, Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onPickArchive,
                    enabled = !importing,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color.White.copy(alpha = 0.2f),
                        disabledContentColor = Color.White.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (importing) "Importing..." else "Select .tar.gz backup",
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (importing) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.14f),
                    )
                    if (currentPath.isNotEmpty()) {
                        Text(
                            text = currentPath,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onCancelImport,
                        enabled = !committing,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Hairline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (committing) "Finalizing import..." else "Cancel import")
                    }
                }

                if (statusText.isNotEmpty()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (importError != null) Color(0xFFFF8A80) else MutedText,
                    )
                }

                if (importedCount > 0 && importFinished) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "$importedCount files ready",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        if (hasPkgList) {
            ReduxPkgInstallerCard()
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OledCard,
            border = BorderStroke(1.dp, Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleGuide() }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "How to create a backup",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MutedText,
                    )
                }

                AnimatedVisibility(visible = showGuide) {
                    Column(
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Run this in your old Termux app to save a portable archive to your home folder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include usr/bin, usr/etc, usr/local", style = MaterialTheme.typography.bodySmall, color = Color.White)
                                Text("Rewrites com.termux paths on import", style = MaterialTheme.typography.labelSmall, color = MutedText)
                            }
                            Switch(
                                checked = includePrefix,
                                onCheckedChange = onIncludePrefixChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = Color.White,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                                ),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, Hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = exportCmd,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = onCopyCommand,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Hairline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Copy command")
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onBack,
            enabled = !importing,
            colors = ButtonDefaults.textButtonColors(contentColor = MutedText),
        ) {
            Text("Back")
        }
        Button(
            onClick = onContinue,
            enabled = !importing,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
                disabledContainerColor = Color.White.copy(alpha = 0.2f),
                disabledContentColor = Color.White.copy(alpha = 0.5f),
            ),
        ) {
            Text(if (importFinished) "Finish" else "Skip import", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ColumnScope.FinishStep(onComplete: () -> Unit) {
    val scale = remember { Animatable(0.6f) }

    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        )
        delay(900)
        onComplete()
    }

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .scale(scale.value)
                .background(Color.White.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "All set",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Opening your terminal...",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
        )
    }
}

private suspend fun importTarGzStaged(
    context: Context,
    uri: Uri,
    onProgress: (Int, String) -> Unit,
    onCommitting: () -> Unit,
    onPkgListFound: () -> Unit,
): String = withContext(Dispatchers.IO) {
    val filesRoot = File(TermuxConstants.TERMUX_FILES_DIR_PATH)
    val stageRoot = File(filesRoot, ".redux/tmp/import_stage")
    val stagePrefix = stageRoot.canonicalPath.trimEnd(File.separatorChar) + File.separator
    val filesPrefix = filesRoot.canonicalPath.trimEnd(File.separatorChar) + File.separator
    val oldBytes = "/data/data/com.termux".encodeToByteArray()
    val newBytes = "/data/data/${context.packageName}".encodeToByteArray()
    val canExactPatch = oldBytes.size == newBytes.size
    var count = 0
    var foundPkgList = false
    val checkActive = { if (!isActive) throw CancellationException() }

    val symlinks = mutableListOf<Pair<String, String>>()
    val modes = mutableListOf<Pair<String, Int>>()

    try {
        if (stageRoot.exists()) stageRoot.deleteRecursively()
        stageRoot.mkdirs()

        context.contentResolver.openInputStream(uri)?.use { raw ->
            GZIPInputStream(BufferedInputStream(raw, 262144), 262144).use { tar ->
                val header = ByteArray(512)
                var pendingLongName: String? = null
                var pendingLongLink: String? = null
                while (true) {
                    ensureActive()
                    val read = readFully(tar, header, checkActive)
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
                        if (size > 0) readFully(tar, buf, checkActive)
                        val text = buf.toString(Charsets.UTF_8).trimEnd('\u0000', '\n')
                        if (typeFlag == 'L') pendingLongName = text else pendingLongLink = text
                        val pad = ((512 - (size % 512)) % 512)
                        if (pad > 0) skipFully(tar, pad, checkActive)
                        continue
                    }

                    val cleanPath = fullName.removePrefix("./").removePrefix("/")
                    val stagedTarget = File(stageRoot, cleanPath)
                    val safe = stagedTarget.canonicalPath.startsWith(stagePrefix)

                    if (safe && typeFlag == '2') {
                        val rawLink = pendingLongLink ?: extractString(header, 157, 100)
                        pendingLongLink = null
                        val fixedLink = rawLink.replace("/data/data/com.termux", "/data/data/${context.packageName}")
                        symlinks.add(cleanPath to fixedLink)
                        count++
                    } else if (safe && typeFlag == '5') {
                        stagedTarget.mkdirs()
                    } else if (safe && (typeFlag == '0' || typeFlag == '\u0000') && !stagedTarget.isDirectory) {
                        stagedTarget.parentFile?.mkdirs()
                        val data = ByteArray(size.toInt())
                        if (size > 0) readFully(tar, data, checkActive)
                        val outData = if (canExactPatch) replaceBytes(data, oldBytes, newBytes) else data
                        FileOutputStream(stagedTarget).use { it.write(outData) }
                        modes.add(cleanPath to mode)
                        count++

                        if (!foundPkgList && (
                                cleanPath == ".redux/tmp/pkg-list.txt" ||
                                    cleanPath == "home/.redux/tmp/pkg-list.txt" ||
                                    cleanPath == "home/pkg-list.txt"
                                )
                        ) {
                            foundPkgList = true
                        }

                        if (count % 25 == 0 || count == 1) {
                            withContext(Dispatchers.Main) { onProgress(count, cleanPath.takeLast(36)) }
                        }
                    } else if (size > 0) {
                        skipFully(tar, size, checkActive)
                    }

                    val padding = ((512 - (size % 512)) % 512)
                    if (padding > 0) skipFully(tar, padding, checkActive)
                }
            }
        } ?: return@withContext "Could not open selected archive."

        ensureActive()
        withContext(Dispatchers.Main) {
            onCommitting()
            onProgress(count, "Applying staged files...")
        }

        // Commit staged files atomically (non-cancellable) only after full archive succeeded
        withContext(NonCancellable) {
            stageRoot.walkTopDown().forEach { src ->
                if (src == stageRoot) return@forEach
                val rel = src.relativeTo(stageRoot).path
                val dst = File(filesRoot, rel)
                if (!dst.canonicalPath.startsWith(filesPrefix)) return@forEach
                if (src.isDirectory) {
                    dst.mkdirs()
                } else {
                    dst.parentFile?.mkdirs()
                    if (dst.exists() || runCatching { Os.lstat(dst.absolutePath) }.isSuccess) {
                        if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
                    }
                    if (!src.renameTo(dst)) {
                        src.copyTo(dst, overwrite = true)
                    }
                }
            }

            for ((rel, mode) in modes) {
                val dst = File(filesRoot, rel)
                if (!dst.exists()) continue
                dst.setReadable(true, (mode and 0x004) == 0)
                dst.setWritable(true, true)
                if ((mode and 0x049) != 0) dst.setExecutable(true, false)
            }

            for ((rel, linkTarget) in symlinks) {
                val dst = File(filesRoot, rel)
                if (!dst.canonicalPath.startsWith(filesPrefix)) continue
                dst.parentFile?.mkdirs()
                if (dst.exists() || runCatching { Os.lstat(dst.absolutePath) }.isSuccess) {
                    if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
                }
                runCatching { Os.symlink(linkTarget, dst.absolutePath) }
            }
        }

        if (foundPkgList) {
            withContext(Dispatchers.Main) { onPkgListFound() }
        }

        "Done! Imported $count files into Termux Redux."
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        "Import failed: ${t.message}"
    } finally {
        withContext(NonCancellable) {
            runCatching { if (stageRoot.exists()) stageRoot.deleteRecursively() }
            runCatching {
                val tmp = stageRoot.parentFile
                if (tmp != null && tmp.exists() && tmp.list()?.isEmpty() == true) tmp.delete()
            }
        }
    }
}

private fun extractString(buf: ByteArray, offset: Int, len: Int): String {
    var end = offset
    val max = offset + len
    while (end < max && buf[end] != 0.toByte()) end++
    return String(buf, offset, end - offset, Charsets.UTF_8)
}

private fun readFully(ins: InputStream, buf: ByteArray, checkActive: () -> Unit): Int {
    var total = 0
    while (total < buf.size) {
        checkActive()
        val n = ins.read(buf, total, minOf(65536, buf.size - total))
        if (n < 0) break
        total += n
    }
    return total
}

private fun skipFully(ins: InputStream, count: Long, checkActive: () -> Unit) {
    var rem = count
    while (rem > 0) {
        checkActive()
        val skipped = ins.skip(minOf(rem, 65536L))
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
