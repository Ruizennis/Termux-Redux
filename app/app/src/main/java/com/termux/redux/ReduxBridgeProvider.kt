package com.termux.redux

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.AudioManager
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.DocumentsContract
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class ReduxBridgeProvider : ContentProvider() {
    companion object {
        fun dispatch(ctx: Context, method: String, extras: Bundle?): Bundle =
            ReduxBridgeProvider().runDispatch(ctx, method, extras)
    }

    internal fun runDispatch(ctx: Context, method: String, extras: Bundle?): Bundle = try {
        when (method) {
            "open" -> handleOpen(ctx, extras)
            "share" -> handleShare(ctx, extras)
            "clip_get" -> handleClipGet(ctx)
            "clip_set" -> handleClipSet(ctx, readText(extras))
            "toast" -> handleToast(ctx, readText(extras), extras?.getBoolean("short", false) == true)
            "vibrate" -> handleVibrate(ctx, extras?.getString("ms")?.toLongOrNull() ?: 200L)
            "dialog" -> handleDialog(ctx, extras)
            else -> fail("Unknown method: $method")
        }
    } catch (t: Throwable) {
        fail(t.message ?: t.javaClass.simpleName)
    }
    override fun onCreate(): Boolean = true
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (Binder.getCallingUid() != Process.myUid()) throw SecurityException("Unauthorized UID")
        val ctx = context ?: return fail("No context")
        return try {
            when (method) {
                "open" -> handleOpen(ctx, extras)
                "share" -> handleShare(ctx, extras)
                "clip_get" -> handleClipGet(ctx)
                "clip_set" -> handleClipSet(ctx, readText(extras))
                "toast" -> handleToast(ctx, readText(extras), extras?.getBoolean("short", false) == true)
                "vibrate" -> handleVibrate(ctx, extras?.getString("ms")?.toLongOrNull() ?: 200L)
                "dialog" -> handleDialog(ctx, extras)
                else -> fail("Unknown method: $method")
            }
        } catch (t: Throwable) {
            fail(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun handleOpen(ctx: Context, extras: Bundle?): Bundle {
        val raw = extras?.getString("target")?.trim().orEmpty()
        if (raw.isEmpty()) return fail("Missing target")
        val forcedMime = extras?.getString("mime")?.trim().orEmpty()
        if (raw.contains("://")) {
            val uri = Uri.parse(raw)
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme !in setOf("http", "https", "mailto", "tel", "geo", "sms", "market")) {
                return fail("Blocked URI scheme: $scheme")
            }
            val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            return ok()
        }
        val file = resolveFile(raw, extras?.getString("cwd"))
        if (!file.exists()) return fail("File not found: ${file.absolutePath}")
        if (file.isDirectory) return openDirectory(ctx, file)
        val isApk = file.extension.equals("apk", true) || forcedMime == "application/vnd.android.package-archive"
        if (isApk) {
            ReduxPrefs.load(ctx)
            val mode = ReduxPrefs.apkInstallerMode
            if (mode == "shizuku") {
                return installApkViaShizuku(file)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
                val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { ctx.startActivity(settings) }
                return fail("Enable 'Install unknown apps' for Redux, then retry.")
            }
            val uri = shareableUri(ctx, file)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            val customPkg = ReduxPrefs.apkInstallerPackage.trim()
            if (mode == "custom" && customPkg.isNotEmpty()) {
                i.setPackage(customPkg)
                val resolved = ctx.packageManager.resolveActivity(i, 0)
                if (resolved == null) {
                    return fail("Package manager '$customPkg' not found or cannot open APKs.")
                }
            }
            ctx.startActivity(i)
            return ok()
        }
        val mime = if (forcedMime.isNotEmpty()) forcedMime else guessMime(file)
        val uri = shareableUri(ctx, file)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        return ok()
    }

    private fun openDirectory(ctx: Context, dir: File): Bundle {
        val path = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        val extPrefix = "/storage/emulated/0"
        val docUri = when {
            path == extPrefix || path.startsWith("$extPrefix/") -> {
                val rel = path.removePrefix(extPrefix).trimStart('/')
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$rel")
            }
            path.startsWith("/sdcard/") || path == "/sdcard" -> {
                val rel = path.removePrefix("/sdcard").trimStart('/')
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$rel")
            }
            else -> DocumentsContract.buildDocumentUri("${ctx.packageName}.documents", path)
        }
        val candidates = listOf(
            DocumentsContract.Document.MIME_TYPE_DIR,
            "resource/folder",
        )
        for (mime in candidates) {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(docUri, mime)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (runCatching { ctx.startActivity(intent) }.isSuccess) return ok()
        }
        return fail("No file manager found to open folder: $path")
    }

    private fun installApkViaShizuku(file: File): Bundle {
        val rish = File(com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/rish")
        if (!rish.exists()) {
            return fail("Shizuku rish is not installed. Set it up in Settings -> Expert mode -> Shizuku & rish.")
        }
        return try {
            val size = file.length()
            val proc = ProcessBuilder(rish.absolutePath, "-c", "pm install -r -S $size")
                .redirectErrorStream(true)
                .start()
            file.inputStream().use { input ->
                proc.outputStream.use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            val out = proc.inputStream.bufferedReader().readText().trim()
            val exit = proc.waitFor()
            if (exit == 0) ok(out) else fail("Shizuku install failed ($exit)${if (out.isNotEmpty()) ": $out" else ""}")
        } catch (t: Throwable) {
            fail("Shizuku install error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun handleShare(ctx: Context, extras: Bundle?): Bundle {
        val target = extras?.getString("target")?.trim().orEmpty()
        val intent = if (target.isNotEmpty()) {
            val file = resolveFile(target, extras?.getString("cwd"))
            if (!file.exists()) return fail("File not found: ${file.absolutePath}")
            if (file.isDirectory) return fail("Cannot share a directory: ${file.absolutePath}")
            val mime = extras?.getString("mime")?.takeIf { it.isNotBlank() } ?: guessMime(file)
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, shareableUri(ctx, file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val text = readText(extras)
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
        }
        ctx.startActivity(Intent.createChooser(intent, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ok()
    }

    private fun handleClipGet(ctx: Context): Bundle {
        val out = AtomicReference("")
        runMain {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = runCatching { cm?.primaryClip }.getOrNull()
            if (clip != null && clip.itemCount > 0) {
                out.set(clip.getItemAt(0).coerceToText(ctx)?.toString().orEmpty())
            }
        }
        return ok(out.get())
    }

    private fun handleClipSet(ctx: Context, text: String): Bundle {
        runMain {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("redux", text))
        }
        return ok()
    }

    private fun handleToast(ctx: Context, text: String, isShort: Boolean): Bundle {
        if (text.isNotEmpty()) {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(ctx, text, if (isShort) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
            }
        }
        return ok()
    }

    private fun handleVibrate(ctx: Context, ms: Long): Bundle {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return ok()
        val dur = ms.coerceIn(10L, 5000L)
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vib?.hasVibrator() == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(dur)
            }
        }
        return ok()
    }

    private fun handleDialog(ctx: Context, extras: Bundle?): Bundle {
        val latch = CountDownLatch(1)
        ReduxDialogActivity.latch = latch
        val i = Intent(ctx, ReduxDialogActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("mode", extras?.getString("mode") ?: "text")
            putExtra("title", extras?.getString("title") ?: "Redux")
            putExtra("hint", extras?.getString("hint") ?: "")
        }
        ctx.startActivity(i)
        latch.await(120, TimeUnit.SECONDS)
        return ok(ReduxDialogActivity.result.get().orEmpty())
    }

    private fun readText(extras: Bundle?): String {
        val inline = extras?.getString("text")
        if (inline != null) return inline
        val fp = extras?.getString("file") ?: return ""
        val f = File(fp)
        return if (f.exists()) f.readText().also { runCatching { f.delete() } } else ""
    }

    private fun resolveFile(raw: String, cwd: String?): File {
        val f = File(raw)
        return if (f.isAbsolute) f else File(cwd ?: "/", raw).canonicalFile
    }

    private fun shareableUri(ctx: Context, file: File): Uri {
        val auth = "${ctx.packageName}.redux.fileprovider"
        return try {
            FileProvider.getUriForFile(ctx, auth, file)
        } catch (_: IllegalArgumentException) {
            val dir = File(ctx.cacheDir, "redux_open").apply { mkdirs() }
            val copy = File(dir, file.name)
            file.copyTo(copy, overwrite = true)
            FileProvider.getUriForFile(ctx, auth, copy)
        }
    }

    private fun guessMime(file: File): String {
        val ext = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    private fun runMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) { block(); return }
        val l = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { try { block() } finally { l.countDown() } }
        l.await(3, TimeUnit.SECONDS)
    }

    private fun ok(out: String = ""): Bundle = Bundle().apply {
        putBoolean("ok", true)
        if (out.isNotEmpty()) putString("out", out)
    }

    private fun fail(err: String): Bundle = Bundle().apply {
        putBoolean("ok", false)
        putString("err", err)
    }
}
