package com.termux.redux.ui
import com.termux.redux.ReduxPrefs
import com.termux.redux.ReduxSetupActivity
import androidx.core.app.NotificationCompat
import android.content.Intent
import android.app.PendingIntent
import android.app.NotificationManager
import android.app.NotificationChannel

import com.termux.redux.ReduxPowerManager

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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

object ReduxPkgInstaller {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var running by mutableStateOf(false); private set
    var done by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var progress by mutableFloatStateOf(0f); private set
    var logText by mutableStateOf(""); private set
    var skipped by mutableStateOf<List<String>>(emptyList()); private set
    var showRawLogs by mutableStateOf(false)
    var transferPkg by mutableStateOf(true)
    var transferPip by mutableStateOf(true)
    var transferFiles by mutableStateOf(true)
    private var activeJob: Job? = null
    private var activeProc: Process? = null
    private val patchedKeys = ConcurrentHashMap.newKeySet<String>()

    private fun backupDpkgOld(prefix: String) {
        val etc = File(prefix, "etc")
        if (!etc.exists()) return
        runCatching {
            etc.walkTopDown().filter { it.isFile && it.name.endsWith(".dpkg-old") }.forEach { old ->
                val bak = File(old.parentFile, old.name.removeSuffix(".dpkg-old") + ".bak")
                if (bak.exists()) bak.delete()
                old.renameTo(bak)
            }
        }
    }

    private fun appendLog(app: Context, line: String) {
        val noisy = line.startsWith("(Reading database") || line.startsWith("Preparing to unpack") || line.startsWith("Unpacking ") || line.startsWith("Selecting previously unselected")
        if (showRawLogs || !noisy) {
            logText = (if (logText.isEmpty()) line else "$logText\n$line").lines().takeLast(60).joinToString("\n")
        }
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
            val extra = if (args.firstOrNull() in setOf("install", "upgrade")) {
                listOf("-o", "Dpkg::Options::=--force-confdef", "-o", "Dpkg::Options::=--force-confnew")
            } else emptyList()
            val pb = ProcessBuilder(listOf(apt.absolutePath) + extra + args).redirectErrorStream(true).redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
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

    private suspend fun patchCachedDebs(app: Context, label: String) = coroutineScope {
        val archDir = File("/data/data/${app.packageName}/cache/apt/archives")
        val debs = archDir.listFiles { f -> f.isFile && f.name.endsWith(".deb") }
            ?.filter { "${it.name}:${it.length()}:${it.lastModified()}" !in patchedKeys }
            ?.sortedBy { it.name }
            ?: return@coroutineScope
        if (debs.isEmpty()) return@coroutineScope
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val hasNativeHook = File(app.applicationInfo.nativeLibraryDir, "libredux_deb_hook.so").exists()
        val sem = Semaphore(if (hasNativeHook) threads else 1)
        val counter = AtomicInteger(0)
        debs.map { deb ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val hook = File(app.applicationInfo.nativeLibraryDir, "libredux_deb_hook.so")
                    val res = if (hook.exists()) {
                        runCatching {
                            val pb = ProcessBuilder(hook.absolutePath)
                                .redirectErrorStream(true)
                            pb.environment()["PATH"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/bin:/system/bin"
                            pb.environment()["PREFIX"] = TermuxConstants.TERMUX_PREFIX_DIR_PATH
                            val pr = pb.start()
                            pr.outputStream.bufferedWriter().use { it.write(deb.absolutePath + "\n") }
                            val out = pr.inputStream.bufferedReader().readText().trim()
                            val code = pr.waitFor()
                            if (code != 0) throw RuntimeException(out.ifEmpty { "hook exit $code" })
                        }
                    } else ReduxDebPatcher.patchDeb(app, deb)
                    val n = counter.incrementAndGet()
                    if (res.isSuccess) {
                        patchedKeys.add("${deb.name}:${deb.length()}:${deb.lastModified()}")
                    } else {
                        withContext(Dispatchers.Main) { appendLog(app, "PATCH ERR ${deb.name}: ${res.exceptionOrNull()?.message}") }
                    }
                    withContext(Dispatchers.Main) { status = "Patching $label ($n/${debs.size}): ${deb.name}" }
                }
            }
        }.awaitAll()
    }

    private const val NOTIF_ID = 42099
    private const val NOTIF_CH = "redux_pkg_install"

    private fun updateNotif(app: Context, text: String, ongoing: Boolean) {
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(NOTIF_CH, "Package Installer", NotificationManager.IMPORTANCE_LOW)
                )
            }
            val pi = PendingIntent.getActivity(
                app, 0,
                Intent(app, ReduxSetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(app, NOTIF_CH)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Redux Package Installer")
                .setContentText(text)
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
                .setContentIntent(pi)
                .build()
            nm.notify(NOTIF_ID, n)
        }
    }

    fun start(ctx: Context) {
        if (running) return
        val app = ctx.applicationContext
        val tmpDir = ReduxDebPatcher.tmpDir()
        val legacyTmpDir = File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".redux/tmp")
        val pkgFile = listOf(
            File(tmpDir, "pkg-list.txt"),
            File(legacyTmpDir, "pkg-list.txt"),
            File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt"),
        ).firstOrNull { it.exists() } ?: File(tmpDir, "pkg-list.txt")
        if (transferPkg && !pkgFile.exists()) { status = "pkg-list.txt not found."; return }
        val pkgs = runCatching {
            pkgFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        }.getOrElse { status = "Read error: ${it.message}"; return }
        running = true; done = false; skipped = emptyList(); logText = ""; progress = 0f
        patchedKeys.clear()
        val netOpts = listOf("-o", "Acquire::http::Pipeline-Depth=16", "-o", "Acquire::Retries=5", "-o", "Acquire::Languages=none", "--fix-missing")
        activeJob = scope.launch {
            try {
                ReduxPowerManager.beginJob(app)
                updateNotif(app, "Installing ${pkgs.size} packages — tap to resume view", true)
                ReduxDebPatcher.ensureAptHook(app)
                if (transferPkg) {
                    withContext(Dispatchers.Main) { status = "Updating package lists..." }
                    runApt(app, listOf("update", "-y") + netOpts)

                    withContext(Dispatchers.Main) { status = "Downloading base upgrades..." }
                    runApt(app, listOf("upgrade", "-y", "-o", "Dpkg::Options::=--force-confold", "-o", "Dpkg::Options::=--force-unsafe-io") + netOpts)

                    val repoPkgs = pkgs.filter { it == "tur-repo" || it == "glibc-repo" }
                    val installed = runCatching {
                        val pb = ProcessBuilder("${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/bin/dpkg-query", "-W", "-f=${'$'}{Package}|${'$'}{Status}\n")
                        val pr = pb.start()
                        val lines = pr.inputStream.bufferedReader().readLines()
                        pr.waitFor()
                        lines.filter { it.endsWith("install ok installed") }.map { it.substringBefore("|") }.toSet()
                    }.getOrDefault(emptySet())
                    val restPkgs = pkgs.filter { it != "tur-repo" && it != "glibc-repo" && it !in installed }
                    withContext(Dispatchers.Main) { appendLog(app, "Skipping ${pkgs.size - repoPkgs.size - restPkgs.size} already-installed package(s).") }
                    val failed = mutableListOf<String>()

                    if (repoPkgs.isNotEmpty()) {
                        withContext(Dispatchers.Main) { status = "Installing repos: ${repoPkgs.joinToString(", ")}" }
                        runApt(app, listOf("install", "-y", "-o", "Dpkg::Options::=--force-unsafe-io") + netOpts + repoPkgs)
                        runApt(app, listOf("update", "-y") + netOpts)
                    }

                    val total = restPkgs.size.coerceAtLeast(1)
                    var completed = 0
                    restPkgs.chunked(50).forEach { chunk ->
                        withContext(Dispatchers.Main) {
                            status = "Downloading batch (${completed + 1}-${(completed + chunk.size).coerceAtMost(total)}/$total)..."
                            progress = completed.toFloat() / total
                        }
                        val dlCode = runApt(app, listOf("install", "-y", "-o", "Dpkg::Options::=--force-unsafe-io") + netOpts + chunk)
                        if (dlCode == 0) {
                            completed += chunk.size
                            withContext(Dispatchers.Main) { progress = completed.toFloat() / total }
                            return@forEach
                        }
                        chunk.forEach { pkg ->
                            withContext(Dispatchers.Main) {
                                status = "Installing (${completed + 1}/$total): $pkg"
                                progress = (completed + 1f) / total
                            }
                            if (runApt(app, listOf("install", "-y", "-o", "Dpkg::Options::=--force-unsafe-io") + netOpts + pkg) != 0) {
                                failed.add(pkg)
                            }
                            completed++
                        }
                    }

                    withContext(Dispatchers.Main) {
                        skipped = failed; done = true; progress = 1f
                        status = if (failed.isEmpty()) "All ${pkgs.size} packages installed!" else "Done — skipped ${failed.size} package(s)."
                    }
                }

                if (transferPip) {
                    val pipList = listOf(
                        File(ReduxDebPatcher.tmpDir(), "pip-list.txt"),
                        File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".redux/tmp/pip-list.txt"),
                        File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pip-list.txt"),
                    ).firstOrNull { it.exists() } ?: File(ReduxDebPatcher.tmpDir(), "pip-list.txt")
                    val pipBin = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/pip")
                    if (!pipList.exists()) {
                        withContext(Dispatchers.Main) { appendLog(app, "No .redux/tmp/pip-list.txt found") }
                    } else if (pipList.exists() && pipBin.exists()) {
                        withContext(Dispatchers.Main) { status = "Restoring pip packages..." }
                        runCatching {
                            val skipped = mutableListOf("").apply { clear() }
                            var reqLines = pipList.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                            val tmpReq = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "tmp/redux-pip.txt")
                            tmpReq.parentFile?.mkdirs()
                            for (attempt in 1..6) {
                                if (reqLines.isEmpty()) break
                                tmpReq.writeText(reqLines.joinToString("\n") + "\n")
                                val pb = ProcessBuilder(pipBin.absolutePath, "install", "--break-system-packages", "-r", tmpReq.absolutePath)
                                    .redirectErrorStream(true)
                                    .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
                                pb.environment()["PREFIX"] = TermuxConstants.TERMUX_PREFIX_DIR_PATH
                                pb.environment()["HOME"] = TermuxConstants.TERMUX_HOME_DIR_PATH
                                pb.environment()["PATH"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/bin:/system/bin"
                                pb.environment()["LD_LIBRARY_PATH"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/lib"
                                pb.environment()["TMPDIR"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/tmp"
                                val pr = pb.start()
                                val out = mutableListOf("")
                                pr.inputStream.bufferedReader().forEachLine { l ->
                                    if (l.isNotBlank()) {
                                        out.add(l)
                                        runCatching { appendLog(app, l) }
                                    }
                                }
                                if (pr.waitFor() == 0) break
                                val bad = out.filter { "No matching distribution found for " in it }
                                    .map { it.substringAfter("No matching distribution found for ").substringBefore("==").substringBefore(" ").trim() }
                                    .filter { it.isNotEmpty() }
                                    .distinct()
                                if (bad.isEmpty()) break
                                skipped.addAll(bad)
                                reqLines = reqLines.filterNot { line -> bad.any { b -> line.startsWith("$b==") || line == b } }
                                withContext(Dispatchers.Main) { appendLog(app, "Skipping unavailable pip packages: ${bad.joinToString(", ")}") }
                            }
                            tmpReq.delete()
                            if (skipped.isNotEmpty()) {
                                withContext(Dispatchers.Main) { appendLog(app, "Done. Skipped missing pip packages: ${skipped.distinct().joinToString(", ")}") }
                            }
                        }
                    }
                }
                backupDpkgOld(TermuxConstants.TERMUX_PREFIX_DIR_PATH)
                ReduxDebPatcher.clearInstallerTmp()
                runCatching { runApt(app, listOf("clean")) }
                withContext(Dispatchers.Main) { running = false }
            } catch (e: CancellationException) {
                    withContext(Dispatchers.Main) { status = "Cancelled." }
                    throw e
            } catch (e: Throwable) {
                    withContext(Dispatchers.Main) {
                        status = "Failed: ${e.message}"
                        appendLog(app, "CRASH GUARD: ${e.message}")
                    }
            } finally {
                    ReduxPowerManager.endJob(app)
                    updateNotif(app, if (done) "Package install complete" else "Package install paused", false)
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
    val showLogs = ReduxPkgInstaller.showRawLogs
    val allOn = ReduxPkgInstaller.transferPkg && ReduxPkgInstaller.transferPip && ReduxPkgInstaller.transferFiles

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = allOn,
                    onClick = {
                        val next = !allOn
                        ReduxPkgInstaller.transferPkg = next
                        ReduxPkgInstaller.transferPip = next
                        ReduxPkgInstaller.transferFiles = next
                    },
                    label = { Text("All") },
                    enabled = !running
                )
                FilterChip(
                    selected = ReduxPkgInstaller.transferPkg,
                    onClick = { ReduxPkgInstaller.transferPkg = !ReduxPkgInstaller.transferPkg },
                    label = { Text("pkg") },
                    enabled = !running
                )
                FilterChip(
                    selected = ReduxPkgInstaller.transferPip,
                    onClick = { ReduxPkgInstaller.transferPip = !ReduxPkgInstaller.transferPip },
                    label = { Text("pip") },
                    enabled = !running
                )
                FilterChip(
                    selected = ReduxPkgInstaller.transferFiles,
                    onClick = { ReduxPkgInstaller.transferFiles = !ReduxPkgInstaller.transferFiles },
                    label = { Text("files") },
                    enabled = !running
                )
            }

            val hasPkgList = remember {
                File(ReduxDebPatcher.tmpDir(), "pkg-list.txt").exists() ||
                    File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".redux/tmp/pkg-list.txt").exists() ||
                    File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pkg-list.txt").exists()
            }
            val hasPipList = remember {
                File(ReduxDebPatcher.tmpDir(), "pip-list.txt").exists() ||
                    File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".redux/tmp/pip-list.txt").exists() ||
                    File(TermuxConstants.TERMUX_HOME_DIR_PATH, "pip-list.txt").exists()
            }
            Text(
                "Found: pkg-list.txt ${if (hasPkgList) "✓" else "✗"}  •  pip-list.txt ${if (hasPipList) "✓" else "✗"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { ReduxPkgInstaller.start(context) },
                    enabled = !running && (ReduxPkgInstaller.transferPkg || ReduxPkgInstaller.transferPip),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (running) "Installing..." else "Start install", fontWeight = FontWeight.SemiBold)
                }
                if (running) {
                    OutlinedButton(onClick = { ReduxPkgInstaller.cancel() }, shape = RoundedCornerShape(50)) {
                        Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                    }
                }
                FilterChip(
                    selected = showLogs,
                    onClick = { ReduxPkgInstaller.showRawLogs = !ReduxPkgInstaller.showRawLogs },
                    label = { Text("Logs") }
                )
            }

            if (running || done || status.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        status.ifEmpty { if (done) "Complete" else "" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (running) {
                        Text(
                            "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (running) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                }
            }

            if (showLogs && logText.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)
                ) {
                    Text(
                        logText,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                    )
                }
            }

            if (skipped.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Skipped (${skipped.size}): ${skipped.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}
