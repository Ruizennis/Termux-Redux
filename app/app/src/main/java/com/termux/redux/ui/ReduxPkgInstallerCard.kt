package com.termux.redux.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.*
import java.io.File

@Composable
fun ReduxPkgInstallerCard() {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var logText by remember { mutableStateOf("") }
    var skipped by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var activeProc by remember { mutableStateOf<Process?>(null) }

    fun appendLog(line: String) {
        val next = (if (logText.isEmpty()) line else "$logText\n$line").lines().takeLast(60).joinToString("\n")
        logText = next
    }

    suspend fun runApt(args: List<String>, onLine: (String) -> Unit): Int = withContext(Dispatchers.IO) {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        val pb = ProcessBuilder(listOf("$prefix/bin/apt-get") + args).redirectErrorStream(true)
        pb.environment().apply {
            put("PREFIX", prefix)
            put("HOME", TermuxConstants.TERMUX_HOME_DIR_PATH)
            put("PATH", "$prefix/bin")
            put("TMPDIR", "$prefix/tmp")
            put("LD_LIBRARY_PATH", "$prefix/lib")
            put("DEBIAN_FRONTEND", "noninteractive")
        }
        val proc = pb.start()
        activeProc = proc
        proc.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { if (it.isNotBlank()) onLine(it) }
        }
        proc.waitFor().also { activeProc = null }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val pkgFile = File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt")
                    if (!pkgFile.exists()) { status = "pkg-list.txt not found."; return@Button }
                    val pkgs = pkgFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                    running = true; done = false; skipped = emptyList(); logText = ""; progress = 0f
                    activeJob = scope.launch {
                        status = "Updating package lists..."
                        runApt(listOf("update", "-y")) { launch(Dispatchers.Main) { appendLog(it) } }
                        status = "Upgrading base packages..."
                        runApt(listOf("upgrade", "-y", "-o", "Dpkg::Options::=--force-confold")) { launch(Dispatchers.Main) { appendLog(it) } }
                        val failed = mutableListOf<String>()
                        pkgs.forEachIndexed { idx, pkg ->
                            status = "Installing (${idx + 1}/${pkgs.size}): $pkg"
                            progress = (idx + 1f) / pkgs.size.coerceAtLeast(1)
                            val code = runApt(listOf("install", "-y", pkg)) { launch(Dispatchers.Main) { appendLog(it) } }
                            if (code != 0) failed.add(pkg)
                        }
                        skipped = failed; running = false; done = true
                        status = if (failed.isEmpty()) "All ${pkgs.size} packages installed!" else "Done — skipped ${failed.size} package(s)."
                    }
                },
                enabled = !running,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (running) "Installing..." else "Install packages", fontWeight = FontWeight.SemiBold)
            }
            if (running) {
                OutlinedButton(onClick = { activeProc?.destroy(); activeJob?.cancel(); running = false; status = "Cancelled." }, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                }
            }
        }
        if (running || done) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (running) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        if (logText.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp)) {
                Text(logText, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState()))
            }
        }
        if (skipped.isNotEmpty()) {
            Text("Skipped: ${skipped.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}
