package com.termux.redux.ui

import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.termux.redux.ReduxDebPatcher
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.*
import java.io.File

object ReduxPkgInstaller {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var running by mutableStateOf(false); private set
    var done by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var progress by mutableFloatStateOf(0f); private set
    var logText by mutableStateOf(""); private set
    var skipped by mutableStateOf<List<String>>(emptyList()); private set
    private var activeJob: Job? = null
    private var activeProc: Process? = null

    private fun appendLog(app: Context, line: String) {
        logText = (if (logText.isEmpty()) line else "$logText\n$line").lines().takeLast(60).joinToString("\n")
        ReduxDebPatcher.appendLog(app, ReduxDebPatcher.setupLogFile(app), line)
    }

    private suspend fun runApt(app: Context, args: List<String>): Int = withContext(Dispatchers.IO) {
        try {
            val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
            val apt = File(prefix, "bin/apt-get")
            if (!apt.exists()) {
                withContext(Dispatchers.Main) { appendLog(app, "ERROR: apt-get missing (bootstrap incomplete)") }
                return@withContext -1
            }
            val pb = ProcessBuilder(listOf(apt.absolutePath) + args).redirectErrorStream(true)
            pb.directory(File(TermuxConstants.TERMUX_HOME_DIR_PATH))
            pb.environment().apply {
                put("PREFIX", prefix)
                put("HOME", TermuxConstants.TERMUX_HOME_DIR_PATH)
                put("PATH", "$prefix/bin:/system/bin")
                put("TMPDIR", "$prefix/tmp")
                put("LD_LIBRARY_PATH", "$prefix/lib")
                val ldPreload = File(prefix, "lib/libtermux-exec-direct-ld-preload.so")
                if (ldPreload.exists()) put("LD_PRELOAD", ldPreload.absolutePath)
                put("DEBIAN_FRONTEND", "noninteractive")
            }
            val proc = pb.start()
            activeProc = proc
            proc.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (line.isNotBlank()) withContext(Dispatchers.Main) { appendLog(app, line) }
                }
            }
            proc.waitFor().also { activeProc = null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            activeProc = null
            withContext(Dispatchers.Main) { appendLog(app, "ERROR: ${e.javaClass.simpleName}: ${e.message}") }
            -1
        }
    }

    private suspend fun patchCachedDebs(app: Context, label: String) = withContext(Dispatchers.IO) {
        val archDir = File("/data/data/${app.packageName}/cache/apt/archives")
        val debs = archDir.listFiles { f -> f.isFile && f.name.endsWith(".deb") }?.sortedBy { it.name } ?: return@withContext
        debs.forEachIndexed { idx, deb ->
            withContext(Dispatchers.Main) { status = "Patching $label (${idx + 1}/${debs.size}): ${deb.name}" }
            val res = ReduxDebPatcher.patchDeb(app, deb)
            if (res.isFailure) {
                withContext(Dispatchers.Main) { appendLog(app, "PATCH ERR ${deb.name}: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    fun start(ctx: Context) {
        if (running) return
        val app = ctx.applicationContext
        val pkgFile = File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt")
        if (!pkgFile.exists()) { status = "pkg-list.txt not found."; return }
        val pkgs = runCatching {
            pkgFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        }.getOrElse { status = "Read error: ${it.message}"; return }
        running = true; done = false; skipped = emptyList(); logText = ""; progress = 0f
        activeJob = scope.launch {
            try {
                ReduxDebPatcher.ensureAptHook(app)
                withContext(Dispatchers.Main) { status = "Updating package lists..." }
                runApt(app, listOf("update", "-y"))
                withContext(Dispatchers.Main) { status = "Downloading base upgrades..." }
                runApt(app, listOf("upgrade", "-y", "-d", "-o", "Dpkg::Options::=--force-confold"))
                patchCachedDebs(app, "base")
                withContext(Dispatchers.Main) { status = "Upgrading base packages..." }
                runApt(app, listOf("upgrade", "-y", "--no-download", "-o", "Dpkg::Options::=--force-confold"))
                val failed = mutableListOf<String>()
                val ordered = pkgs.sortedBy { if (it == "tur-repo" || it == "glibc-repo") 0 else 1 }
                ordered.forEachIndexed { idx, pkg ->
                    withContext(Dispatchers.Main) {
                        status = "Installing (${idx + 1}/${pkgs.size}): $pkg"
                        progress = (idx + 1f) / pkgs.size.coerceAtLeast(1)
                    }
                    runApt(app, listOf("install", "-y", "-d", pkg))
                    patchCachedDebs(app, pkg)
                    if (runApt(app, listOf("install", "-y", "--no-download", pkg)) != 0) failed.add(pkg)
                    if (pkg == "tur-repo" || pkg == "glibc-repo") runApt(app, listOf("update", "-y"))
                }
                withContext(Dispatchers.Main) {
                    skipped = failed; done = true
                    status = if (failed.isEmpty()) "All ${pkgs.size} packages installed!" else "Done — skipped ${failed.size} package(s)."
                }
            } catch (e: CancellationException) {
                withContext(Dispatchers.Main) { status = "Cancelled." }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    status = "Failed: ${e.message}"
                    appendLog(app, "CRASH GUARD: ${e.message}")
                }
            } finally {
                withContext(Dispatchers.Main) { running = false }
            }
        }
    }

    fun cancel() {
        activeProc?.destroy()
        activeJob?.cancel()
        running = false
        status = "Cancelled."
    }
}

@Composable
fun ReduxPkgInstallerCard() {
    val context = LocalContext.current
    val running = ReduxPkgInstaller.running
    val done = ReduxPkgInstaller.done
    val status = ReduxPkgInstaller.status
    val progress = ReduxPkgInstaller.progress
    val logText = ReduxPkgInstaller.logText
    val skipped = ReduxPkgInstaller.skipped

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { ReduxPkgInstaller.start(context) },
                enabled = !running,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (running) "Installing..." else "Install packages", fontWeight = FontWeight.SemiBold)
            }
            if (running) {
                OutlinedButton(onClick = { ReduxPkgInstaller.cancel() }, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                }
            }
        }
        if (running || done || status.isNotEmpty()) {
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
