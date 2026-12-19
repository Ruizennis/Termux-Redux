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
import androidx.compose.ui.platform.LocalContext
import com.termux.redux.ReduxDebPatcher
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.*
import java.io.File

@Composable
fun ReduxPkgInstallerCard() {
    val context = LocalContext.current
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
        logText = (if (logText.isEmpty()) line else "$logText\n$line").lines().takeLast(60).joinToString("\n")
        ReduxDebPatcher.appendLog(context, ReduxDebPatcher.setupLogFile(context), line)
    }

    suspend fun runApt(args: List<String>): Int = withContext(Dispatchers.IO) {
        try {
            val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
            val apt = File(prefix, "bin/apt-get")
            val cmd = if (apt.exists()) listOf(apt.absolutePath) + args
                      else listOf("$prefix/bin/sh", "-c", "apt-get " + args.joinToString(" "))
            val pb = ProcessBuilder(cmd).redirectErrorStream(true)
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
                    if (line.isNotBlank()) withContext(Dispatchers.Main) { appendLog(line) }
                }
            }
            proc.waitFor().also { activeProc = null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            activeProc = null
            withContext(Dispatchers.Main) { appendLog("ERROR: ${e.javaClass.simpleName}: ${e.message}") }
            -1
        }
    }


    suspend fun patchCachedDebs() = withContext(Dispatchers.IO) {
        val archDir = File("/data/data/${context.packageName}/cache/apt/archives")
        archDir.listFiles { f -> f.isFile && f.name.endsWith(".deb") }?.forEach { deb ->
            val res = ReduxDebPatcher.patchDeb(context, deb)
            if (res.isFailure) {
                withContext(Dispatchers.Main) { appendLog("PATCH ERR ${deb.name}: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val pkgFile = File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt")
                    if (!pkgFile.exists()) { status = "pkg-list.txt not found."; return@Button }
                    val pkgs = runCatching {
                        pkgFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                    }.getOrElse { status = "Read error: ${it.message}"; return@Button }
                    running = true; done = false; skipped = emptyList(); logText = ""; progress = 0f
                    activeJob = scope.launch {
                        try {
                            ReduxDebPatcher.ensureAptHook(context)
                            status = "Updating package lists..."
                            runApt(listOf("update", "-y"))
                            status = "Downloading base upgrades..."
                            runApt(listOf("upgrade", "-y", "-d", "-o", "Dpkg::Options::=--force-confold"))
                            status = "Patching base .debs..."
                            patchCachedDebs()
                            status = "Upgrading base packages..."
                            runApt(listOf("upgrade", "-y", "--no-download", "-o", "Dpkg::Options::=--force-confold"))
                            val failed = mutableListOf<String>()
                            val ordered = pkgs.sortedBy { if (it == "tur-repo" || it == "glibc-repo") 0 else 1 }
                            ordered.forEachIndexed { idx, pkg ->
                                status = "Installing (${idx + 1}/${pkgs.size}): $pkg"
                                progress = (idx + 1f) / pkgs.size.coerceAtLeast(1)
                                runApt(listOf("install", "-y", "-d", pkg))
                                patchCachedDebs()
                                if (runApt(listOf("install", "-y", "--no-download", pkg)) != 0) failed.add(pkg)
                                if (pkg == "tur-repo" || pkg == "glibc-repo") runApt(listOf("update", "-y"))
                            }
                            skipped = failed; done = true
                            status = if (failed.isEmpty()) "All ${pkgs.size} packages installed!" else "Done — skipped ${failed.size} package(s)."
                        } catch (e: CancellationException) {
                            status = "Cancelled."
                        } catch (e: Throwable) {
                            status = "Failed: ${e.message}"
                            appendLog("CRASH GUARD: ${e.message}")
                        } finally {
                            running = false
                        }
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
