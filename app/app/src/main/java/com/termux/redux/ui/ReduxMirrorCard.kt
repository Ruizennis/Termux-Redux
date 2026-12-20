package com.termux.redux.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val PRESET_MIRRORS = listOf(
    "Cloudflare" to "https://packages-cf.termux.dev/apt/termux-main",
    "Official" to "https://packages.termux.dev/apt/termux-main",
    "Berkeley" to "https://mirrors.ocf.berkeley.edu/termux/termux-main",
    "Grimler" to "https://grimler.se/termux/termux-main"
)

@Composable
fun ReduxMirrorCard() {
    val scope = rememberCoroutineScope()
    val sourcesFile = remember { File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "etc/apt/sources.list") }
    var mirrorUrl by remember {
        val current = runCatching {
            sourcesFile.readLines().firstOrNull { it.trim().startsWith("deb ") }
                ?.trim()?.split(Regex("\\s+"))?.getOrNull(1).orEmpty()
        }.getOrDefault("")
        mutableStateOf(current.ifEmpty { PRESET_MIRRORS.first().second })
    }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    ReduxCard(title = "Mirror Manager") {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            PRESET_MIRRORS.forEach { (label, url) ->
                FilterChip(
                    selected = mirrorUrl.trimEnd('/') == url,
                    onClick = { mirrorUrl = url },
                    label = { Text(label) },
                    enabled = !busy
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = mirrorUrl,
            onValueChange = { mirrorUrl = it },
            label = { Text("Mirror URL") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val clean = mirrorUrl.trim().trimEnd('/')
                if (!clean.startsWith("http")) { status = "URL must start with http:// or https://"; return@Button }
                busy = true
                status = "Saving & updating..."
                scope.launch(Dispatchers.IO) {
                    val ok = runCatching {
                        sourcesFile.parentFile?.mkdirs()
                        sourcesFile.writeText("deb $clean stable main\n")
                        val apt = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/apt-get")
                        if (!apt.exists()) return@runCatching true
                        val pb = ProcessBuilder(apt.absolutePath, "update", "-y")
                            .redirectErrorStream(true)
                        pb.environment()["PREFIX"] = TermuxConstants.TERMUX_PREFIX_DIR_PATH
                        pb.environment()["HOME"] = TermuxConstants.TERMUX_HOME_DIR_PATH
                        pb.environment()["PATH"] = "${TermuxConstants.TERMUX_PREFIX_DIR_PATH}/bin:/system/bin"
                        val pr = pb.start()
                        pr.inputStream.bufferedReader().readText()
                        pr.waitFor() == 0
                    }.getOrDefault(false)
                    withContext(Dispatchers.Main) {
                        busy = false
                        status = if (ok) "Mirror applied & updated!" else "Saved mirror (apt update failed)"
                    }
                }
            },
            enabled = !busy,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (busy) "Updating..." else "Apply & update", fontWeight = FontWeight.SemiBold)
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
