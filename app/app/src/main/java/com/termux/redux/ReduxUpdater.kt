package com.termux.redux

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object ReduxUpdater {
    data class ArtifactInfo(
        val name: String,
        val sizeBytes: Long,
        val createdAt: String,
        val sha: String,
        val downloadUrl: String,
    ) {
        val sizeLabel: String get() = "%.1f MB".format(sizeBytes / (1024.0 * 1024.0))
        val shortDate: String get() = createdAt.replace("T", " ").take(16)
    }

    suspend fun fetchLatestInfo(repo: String, pat: String): Result<ArtifactInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://api.github.com/repos/${repo.trim()}/actions/artifacts?per_page=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 15000
                readTimeout = 15000
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("GitHub API error ($code)")
            val arr = JSONObject(body).optJSONArray("artifacts")
            if (arr == null || arr.length() == 0) error("No workflow artifacts found.")
            val latest = arr.getJSONObject(0)
            val dlUrl = latest.optString("archive_download_url")
            if (dlUrl.isBlank()) error("Missing download URL.")
            val sha = latest.optJSONObject("workflow_run")?.optString("head_sha").orEmpty().take(7)
            ArtifactInfo(
                name = latest.optString("name", "redux-apk"),
                sizeBytes = latest.optLong("size_in_bytes", 0L),
                createdAt = latest.optString("created_at", ""),
                sha = sha,
                downloadUrl = dlUrl,
            )
        }
    }

    suspend fun downloadAndInstallLatest(
        context: Context,
        repo: String,
        pat: String,
        onStatus: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        if (pat.isBlank()) return@withContext "Add a GitHub PAT first (required to download workflow artifacts)."
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val zipFile = File(updatesDir, "redux-artifact.zip")
        val apkFile = File(updatesDir, "redux-update.apk")
        runCatching {
            withContext(Dispatchers.Main) { onStatus("Checking latest build...") }
            val info = fetchLatestInfo(repo, pat).getOrThrow()
            val label = buildString {
                append(info.name)
                if (info.sha.isNotBlank()) append(" (${info.sha})")
                if (info.sizeBytes > 0) append(" • ${info.sizeLabel}")
            }
            withContext(Dispatchers.Main) { onStatus("Downloading $label...") }

            if (zipFile.exists()) zipFile.delete()
            if (apkFile.exists()) apkFile.delete()

            val apiConn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 20000
                readTimeout = 30000
            }
            val apiCode = apiConn.responseCode
            val dlConn = if (apiCode in 301..308) {
                val loc = apiConn.getHeaderField("Location") ?: error("Redirect missing Location")
                apiConn.disconnect()
                (URL(loc).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 90000
                }
            } else {
                apiConn
            }
            if (dlConn.responseCode !in 200..299) error("Download failed (${dlConn.responseCode})")

            val totalBytes = dlConn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            var readTotal = 0L
            var lastUiMs = 0L
            dlConn.inputStream.use { inp ->
                FileOutputStream(zipFile).use { out ->
                    val buf = ByteArray(32768)
                    while (true) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        readTotal += n
                        val now = System.currentTimeMillis()
                        if (now - lastUiMs > 250) {
                            lastUiMs = now
                            val mb = readTotal / (1024.0 * 1024.0)
                            val msg = if (totalBytes > 0) {
                                val pct = ((readTotal * 100) / totalBytes).coerceIn(0, 100)
                                "Downloading: %.1f / %.1f MB (%d%%)".format(mb, totalBytes / (1024.0 * 1024.0), pct)
                            } else "Downloading: %.1f MB".format(mb)
                            withContext(Dispatchers.Main) { onStatus(msg) }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) { onStatus("Extracting APK...") }
            var foundApk = false
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name.endsWith(".apk")) {
                        FileOutputStream(apkFile).use { out -> zis.copyTo(out) }
                        foundApk = true
                        break
                    }
                }
            }
            if (!foundApk) error("No .apk found inside artifact zip.")

            withContext(Dispatchers.Main) {
                onStatus("Launching installer...")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.redux.fileprovider", apkFile)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
            "Ready to install $label"
        }.getOrElse { "Error: ${it.message}" }.also {
            if (zipFile.exists()) zipFile.delete()
        }
    }
}
