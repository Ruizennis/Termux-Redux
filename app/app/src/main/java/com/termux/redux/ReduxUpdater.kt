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
    suspend fun downloadAndInstallLatest(
        context: Context,
        repo: String,
        pat: String,
        onStatus: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        if (pat.isBlank()) return@withContext "Add a GitHub PAT first (required to download workflow artifacts)."
        runCatching {
            withContext(Dispatchers.Main) { onStatus("Finding latest workflow artifact...") }
            val listUrl = URL("https://api.github.com/repos/${repo.trim()}/actions/artifacts?per_page=1")
            val listConn = (listUrl.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 15000
                readTimeout = 15000
            }
            val code = listConn.responseCode
            val body = (if (code in 200..299) listConn.inputStream else listConn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) return@runCatching "GitHub API error ($code)"

            val artifacts = JSONObject(body).optJSONArray("artifacts")
            if (artifacts == null || artifacts.length() == 0) return@runCatching "No artifacts found."
            val latest = artifacts.getJSONObject(0)
            val downloadUrl = latest.optString("archive_download_url")
            val artifactName = latest.optString("name")
            if (downloadUrl.isBlank()) return@runCatching "Missing download URL."

            withContext(Dispatchers.Main) { onStatus("Downloading $artifactName...") }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "redux-update.apk")
            if (apkFile.exists()) apkFile.delete()

            val dlConn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 20000
                readTimeout = 60000
            }
            if (dlConn.responseCode !in 200..299) return@runCatching "Download failed (${dlConn.responseCode})"

            var foundApk = false
            ZipInputStream(dlConn.inputStream).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name.endsWith(".apk")) {
                        FileOutputStream(apkFile).use { out -> zis.copyTo(out) }
                        foundApk = true
                        break
                    }
                }
            }
            if (!foundApk) return@runCatching "No .apk found inside artifact zip."

            withContext(Dispatchers.Main) {
                onStatus("Launching installer...")
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.redux.fileprovider",
                    apkFile,
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
            "Ready to install $artifactName"
        }.getOrElse { "Error: ${it.message}" }
    }
}
