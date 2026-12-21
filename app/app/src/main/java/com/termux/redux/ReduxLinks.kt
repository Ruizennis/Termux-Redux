package com.termux.redux

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import android.graphics.Color
import com.termux.view.TerminalRenderer
import com.termux.view.TerminalView
import java.util.regex.Pattern

object ReduxLinks {
    private val URL_PATTERN = Pattern.compile(
        "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)",
        Pattern.CASE_INSENSITIVE
    )
    @Volatile private var lastUrl: String? = null
    @Volatile private var lastTapMs: Long = 0L

    @JvmStatic
    fun applyPrefs(ctx: Context) {
        ReduxPrefs.load(ctx)
        TerminalRenderer.sLinkHighlightEnabled = ReduxPrefs.highlightLinks
        TerminalRenderer.sLinkColor = runCatching { Color.parseColor(ReduxPrefs.linkColorHex) }.getOrDefault(0xFF64B5F6.toInt())
    }

    fun init(ctx: Context? = null) {
        ctx?.let { applyPrefs(it) }
        TerminalView.sUrlDoubleTapHandler = TerminalView.UrlTapHandler { c, line, col ->
            val url = findUrlAt(line, col) ?: return@UrlTapHandler false
            lastUrl = null; lastTapMs = 0L
            openUrl(c, url)
            true
        }
        TerminalView.sUrlTapHandler = TerminalView.UrlTapHandler { ctx, line, col ->
            val url = findUrlAt(line, col) ?: return@UrlTapHandler false
            val now = SystemClock.elapsedRealtime()
            if (url == lastUrl && (now - lastTapMs) <= 900L) {
                lastUrl = null
                lastTapMs = 0L
                openUrl(ctx, url)
            } else {
                lastUrl = url
                lastTapMs = now
                Toast.makeText(ctx, "Tap again to open link", Toast.LENGTH_SHORT).show()
            }
            true
        }
    }

    @JvmStatic
    fun findUrlAt(line: String?, col: Int): String? {
        if (line.isNullOrEmpty() || col < 0) return null
        val m = URL_PATTERN.matcher(line)
        while (m.find()) {
            var url = m.group(1) ?: continue
            val start = m.start(1)
            var end = m.end(1)
            while (url.isNotEmpty() && url.last() in charArrayOf('.', ',', ';', ':', ')', ']', '>', '\'', '"')) {
                url = url.dropLast(1)
                end--
            }
            if (col in start until end && url.isNotEmpty()) return url
        }
        return null
    }

    @JvmStatic
    fun openUrl(ctx: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
    }
}
