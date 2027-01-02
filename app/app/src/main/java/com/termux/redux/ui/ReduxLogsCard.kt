package com.termux.redux.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.termux.redux.ReduxDebPatcher
import com.termux.redux.ReduxPrefs
import com.termux.shared.termux.TermuxConstants

private fun readReduxLogEntries(context: Context): List<String> {
    val files = listOf(ReduxDebPatcher.setupLogFile(context), ReduxDebPatcher.debLogFile(context))
    val lines = mutableListOf<String>()
    for (file in files) {
        if (file.exists() && file.length() > 0) {
            runCatching {
                file.readLines()
                    .filter { it.isNotBlank() }
                    .takeLast(150)
                    .forEach { lines.add(it) }
            }
        }
    }
    return lines
}

@Composable
fun ReduxLogsCard(
    onOpenLogsScreen: () -> Unit = {},
) {
    val context = LocalContext.current
    var logDeb by remember { mutableStateOf(ReduxPrefs.logDebPatches) }
    var logApp by remember { mutableStateOf(ReduxPrefs.logAppEvents) }
    var logIo by remember { mutableStateOf(ReduxPrefs.logTerminalIo) }
    val anyEnabled = logDeb || logApp || logIo

    ReduxCard(
        title = "Logs",
        onRevert = if (anyEnabled) {
            {
                logDeb = false
                logApp = false
                logIo = false
                ReduxPrefs.save(context) {
                    putBoolean("log_deb_patches", false)
                    putBoolean("log_app_events", false)
                    putBoolean("log_terminal_io", false)
                }
            }
        } else {
            null
        },
    ) {
        Text(
            "Opt-in only · centralized diagnostic logs",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow(
            icon = Icons.Rounded.ManageHistory,
            title = "Log .deb patches",
            subtitle = "Record packages patched for ${TermuxConstants.TERMUX_PACKAGE_NAME}",
            checked = logDeb,
            onCheckedChange = {
                logDeb = it
                ReduxPrefs.save(context) { putBoolean("log_deb_patches", it) }
            },
        )
        SwitchRow(
            icon = Icons.Rounded.EventNote,
            title = "Log app events",
            subtitle = "Capture lifecycle, theme, and bridge events",
            checked = logApp,
            onCheckedChange = {
                logApp = it
                ReduxPrefs.save(context) { putBoolean("log_app_events", it) }
            },
        )
        SwitchRow(
            icon = Icons.Rounded.Terminal,
            title = "Log terminal I/O",
            subtitle = "Record escape sequences and session errors",
            checked = logIo,
            onCheckedChange = {
                logIo = it
                ReduxPrefs.save(context) { putBoolean("log_terminal_io", it) }
            },
        )

        AnimatedVisibility(
            visible = anyEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = { onOpenLogsScreen() },
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("View logs")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReduxLogsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(readReduxLogEntries(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var warningsErrorsOnly by remember { mutableStateOf(false) }

    val filtered = remember(entries, searchQuery, warningsErrorsOnly) {
        entries.filter { line ->
            val matchesLevel = if (warningsErrorsOnly) {
                line.contains(" W ", ignoreCase = false) ||
                    line.contains(" E ", ignoreCase = false) ||
                    line.contains("WARN", ignoreCase = true) ||
                    line.contains("ERR", ignoreCase = true) ||
                    line.contains("FAIL", ignoreCase = true)
            } else {
                true
            }
            val matchesSearch = if (searchQuery.isBlank()) true else line.contains(searchQuery, ignoreCase = true)
            matchesLevel && matchesSearch
        }
    }

    fun reportText(): String =
        if (filtered.isEmpty()) "No log entries recorded." else filtered.joinToString("\n")

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(reportText().toByteArray()) }
            Toast.makeText(context, "Report saved", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Logs", fontWeight = FontWeight.Medium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { entries = readReduxLogEntries(context) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh logs")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                "Redux diagnostics and recent app logs",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Redux logs", reportText()))
                                    Toast.makeText(context, "Report copied", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Text("Copy report")
                            }
                            TextButton(
                                onClick = { saveLauncher.launch("redux-logs.txt") },
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Text("Save report")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Recent entries",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search logs") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                FilterChip(
                    selected = warningsErrorsOnly,
                    onClick = { warningsErrorsOnly = !warningsErrorsOnly },
                    label = { Text("Warnings and errors") },
                    shape = RoundedCornerShape(12.dp),
                )
            }

            if (filtered.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (entries.isEmpty()) "No log entries yet." else "No entries match your filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(filtered) { line ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
