package com.termux.redux.ui

import com.termux.shared.termux.TermuxConstants

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.termux.redux.ReduxDebPatcher
import com.termux.redux.ReduxPrefs
import java.io.File

@Composable
fun ReduxLogsCard() {
    val context = LocalContext.current
    var disableAll by remember { mutableStateOf(ReduxPrefs.disableAllLogs) }
    var logDeb by remember { mutableStateOf(ReduxPrefs.logDebPatches) }
    var showViewer by remember { mutableStateOf(false) }
    var viewerText by remember { mutableStateOf("") }

    fun combinedLogs(): String {
        val parts = listOf(ReduxDebPatcher.setupLogFile(context), ReduxDebPatcher.debLogFile(context))
            .filter { it.exists() && it.length() > 0 }
        return if (parts.isEmpty()) "No logs yet." else parts.joinToString("\n\n") { "=== ${it.name} ===\n${it.readText()}" }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(combinedLogs().toByteArray()) }
            Toast.makeText(context, "Logs saved", Toast.LENGTH_SHORT).show()
        }
    }

    ReduxCard(title = "Logs") {
        SwitchRow(
            icon = Icons.Rounded.DoNotDisturbOn,
            title = "Disable all logs",
            subtitle = "Stop writing local setup & patch logs",
            checked = disableAll,
            onCheckedChange = {
                disableAll = it
                ReduxPrefs.save(context) { putBoolean("disable_all_logs", it) }
            },
        )
        SwitchRow(
            icon = Icons.Rounded.Description,
            title = "Log .deb patches",
            subtitle = "Record every package patched for ${TermuxConstants.TERMUX_PACKAGE_NAME}",
            checked = logDeb && !disableAll,
            onCheckedChange = {
                if (!disableAll) {
                    logDeb = it
                    ReduxPrefs.save(context) { putBoolean("log_deb_patches", it) }
                }
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { viewerText = combinedLogs(); showViewer = true }) { Text("View") }
            TextButton(onClick = {
                val f = File(ReduxDebPatcher.logDir(context), "redux-logs.txt").apply { writeText(combinedLogs()) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.redux.fileprovider", f)
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(i, "Share Redux logs"))
            }) { Text("Share") }
            TextButton(onClick = { saveLauncher.launch("redux-logs.txt") }) { Text("Save") }
            TextButton(onClick = {
                ReduxDebPatcher.clearLogs(context)
                Toast.makeText(context, "Logs cleared", Toast.LENGTH_SHORT).show()
            }) { Text("Clear") }
        }
    }

    if (showViewer) {
        AlertDialog(
            onDismissRequest = { showViewer = false },
            title = { Text("Redux logs") },
            text = {
                Text(viewerText, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()))
            },
            confirmButton = { TextButton(onClick = { showViewer = false }) { Text("Close") } },
        )
    }
}
