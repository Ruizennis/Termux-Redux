package com.termux.redux.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private data class MirrorEntry(
    val name: String,
    val url: String,
    val region: String,
    val custom: Boolean = false,
)

private val MIRROR_REGIONS = listOf("All", "Default", "North America", "Europe", "Asia", "Oceania", "Custom")

private val BUILTIN_MIRRORS = listOf(
    MirrorEntry("Cloudflare CDN (Default)", "https://packages-cf.termux.dev/apt/termux-main", "Default"),
    MirrorEntry("Official Termux", "https://packages.termux.dev/apt/termux-main", "Default"),
    MirrorEntry("UC Berkeley OCF", "https://mirrors.ocf.berkeley.edu/termux/termux-main", "North America"),
    MirrorEntry("Freedif (NA)", "https://mirror.freedif.org/termux/termux-main", "North America"),
    MirrorEntry("Grimler (Sweden)", "https://grimler.se/termux/termux-main", "Europe"),
    MirrorEntry("PlugDev (France)", "https://mirrors.de.sahilister.net/termux/termux-main", "Europe"),
    MirrorEntry("FAU (Germany)", "https://ftp.fau.de/termux/termux-main", "Europe"),
    MirrorEntry("Tuna (China)", "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main", "Asia"),
    MirrorEntry("USTC (China)", "https://mirrors.ustc.edu.cn/termux/apt/termux-main", "Asia"),
    MirrorEntry("KHU (South Korea)", "https://mirror.khu.ac.kr/termux/termux-main", "Asia"),
    MirrorEntry("AARNet (Australia)", "https://mirror.aarnet.edu.au/pub/termux/termux-main", "Oceania"),
)

private fun loadCustomMirrors(ctx: Context): List<MirrorEntry> {
    val raw = ctx.getSharedPreferences("termux_redux_prefs", Context.MODE_PRIVATE)
        .getString("custom_mirrors", "") ?: ""
    if (raw.isBlank()) return emptyList()
    return raw.lines().mapNotNull { line ->
        val parts = line.split("|", limit = 2)
        if (parts.size == 2 && parts[1].startsWith("http")) MirrorEntry(parts[0], parts[1], "Custom", custom = true)
        else null
    }
}

private fun saveCustomMirrors(ctx: Context, list: List<MirrorEntry>) {
    val enc = list.joinToString("\n") { "${it.name}|${it.url}" }
    ctx.getSharedPreferences("termux_redux_prefs", Context.MODE_PRIVATE)
        .edit().putString("custom_mirrors", enc).apply()
}

private fun pingMirrorMs(baseUrl: String): Int {
    return runCatching {
        val t0 = System.currentTimeMillis()
        val conn = (URL("${baseUrl.trimEnd('/')}/dists/stable/Release").openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 3000
            readTimeout = 3000
            instanceFollowRedirects = true
        }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..399) (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1) else -1
    }.getOrDefault(-1)
}

@Composable
fun ReduxMirrorCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourcesFile = remember { File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "etc/apt/sources.list") }

    var customMirrors by remember { mutableStateOf(loadCustomMirrors(context)) }
    var selectedRegion by remember { mutableStateOf("All") }
    val allMirrors = BUILTIN_MIRRORS + customMirrors
    val visibleMirrors = if (selectedRegion == "All") allMirrors else allMirrors.filter { it.region == selectedRegion }

    var selectedUrl by remember {
        val cur = runCatching {
            sourcesFile.readLines().firstOrNull { it.trim().startsWith("deb ") }
                ?.trim()?.split(Regex("\\s+"))?.getOrNull(1).orEmpty().trimEnd('/')
        }.getOrDefault("")
        mutableStateOf(cur.ifEmpty { BUILTIN_MIRRORS.first().url })
    }
    var latencies by remember { mutableStateOf(mapOf("" to 0) - "") }
    var testing by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MIRROR_REGIONS.forEach { region ->
                FilterChip(
                    selected = selectedRegion == region,
                    onClick = { selectedRegion = region },
                    label = { Text(region) },
                    shape = RoundedCornerShape(50),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            visibleMirrors.forEachIndexed { idx, m ->
                val active = selectedUrl.trimEnd('/') == m.url.trimEnd('/')
                val ms = latencies[m.url]
                val topR = if (idx == 0) 20.dp else 4.dp
                val botR = if (idx == visibleMirrors.lastIndex) 20.dp else 4.dp
                Surface(
                    shape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = botR, bottomEnd = botR),
                    color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth().clickable { selectedUrl = m.url },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
                            Text(m.url.removePrefix("https://").removePrefix("http://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (ms != null) {
                            Text(
                                if (ms > 0) "${ms}ms" else "err",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ms > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                        if (m.custom) {
                            IconButton(onClick = {
                                val next = customMirrors.filterNot { it.url == m.url }
                                customMirrors = next
                                saveCustomMirrors(context, next)
                                if (selectedUrl == m.url) selectedUrl = BUILTIN_MIRRORS.first().url
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        RadioButton(selected = active, onClick = { selectedUrl = m.url })
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    testing = true
                    status = "Testing mirrors..."
                    scope.launch(Dispatchers.IO) {
                        val results = visibleMirrors.map { m ->
                            async { m.url to pingMirrorMs(m.url) }
                        }.awaitAll().toMap()
                        val best = results.filterValues { it > 0 }.minByOrNull { it.value }
                        withContext(Dispatchers.Main) {
                            latencies = latencies + results
                            testing = false
                            if (best != null) {
                                val name = visibleMirrors.firstOrNull { it.url == best.key }?.name ?: best.key
                                status = "Fastest: $name (${best.value}ms)"
                            } else {
                                status = "No mirrors responded"
                            }
                        }
                    }
                },
                enabled = !testing && !applying && visibleMirrors.isNotEmpty(),
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Speed, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (testing) "Testing..." else "Test speed")
            }
            OutlinedButton(
                onClick = { showAdd = true },
                enabled = !applying,
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Custom")
            }
        }

        Button(
            onClick = {
                applying = true
                status = "Applying mirror & updating..."
                val chosen = selectedUrl.trim().trimEnd('/')
                scope.launch(Dispatchers.IO) {
                    val ok = runCatching {
                        sourcesFile.parentFile?.mkdirs()
                        sourcesFile.writeText("deb $chosen stable main\n")
                        runCatching {
                            val termuxEtc = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "etc/termux")
                            val mirrorsDir = File(termuxEtc, "mirrors")
                            val chosenLink = File(termuxEtc, "chosen_mirrors")
                            val host = chosen.removePrefix("https://").removePrefix("http://").substringBefore("/")
                            var match: File? = null
                            if (mirrorsDir.exists()) {
                                mirrorsDir.walkTopDown().forEach { f ->
                                    if (match == null && f.isFile && runCatching { f.readText().contains(host) }.getOrDefault(false)) {
                                        match = f
                                    }
                                }
                            }
                            val target = match ?: File(mirrorsDir, "default")
                            if (target.exists()) {
                                if (chosenLink.exists() || runCatching { android.system.Os.lstat(chosenLink.absolutePath) }.isSuccess) {
                                    chosenLink.delete()
                                }
                                android.system.Os.symlink(target.absolutePath, chosenLink.absolutePath)
                            }
                        }
                        val apt = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/apt-get")
                        if (!apt.exists()) return@runCatching true
                        val pb = ProcessBuilder(apt.absolutePath, "update", "-y").redirectErrorStream(true)
                        pb.environment()["PREFIX"] = TermuxConstants.TERMUX_PREFIX_DIR_PATH
                        pb.environment()["HOME"] = TermuxConstants.TERMUX_HOME_DIR_PATH
                        pb.environment()["PATH"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/bin:/system/bin"
                        val pr = pb.start()
                        pr.inputStream.bufferedReader().readText()
                        pr.waitFor() == 0
                    }.getOrDefault(false)
                    withContext(Dispatchers.Main) {
                        applying = false
                        status = if (ok) "Mirror applied & updated!" else "Saved mirror (apt update failed)"
                    }
                }
            },
            enabled = !applying,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (applying) "Updating..." else "Apply & update", fontWeight = FontWeight.SemiBold)
        }
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add custom mirror") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Mirror URL") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanUrl = url.trim().trimEnd('/')
                    if (cleanUrl.startsWith("http")) {
                        val entry = MirrorEntry(name.trim().ifEmpty { cleanUrl.removePrefix("https://").removePrefix("http://").substringBefore("/") }, cleanUrl, "Custom", custom = true)
                        val next = customMirrors.filterNot { it.url == cleanUrl } + entry
                        customMirrors = next
                        saveCustomMirrors(context, next)
                        selectedUrl = cleanUrl
                        selectedRegion = "Custom"
                    }
                    showAdd = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("Cancel") }
            },
        )
    }
}
