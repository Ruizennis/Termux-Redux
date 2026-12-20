package com.termux.redux

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.termux.view.TerminalView
import java.util.regex.Pattern

object ReduxLinks {
    private val URL_PATTERN = Pattern.compile(
        "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)",
        Pattern.CASE_INSENSITIVE
    )

    @JvmStatic
    fun init() {
        TerminalView.sUrlTapHandler = TerminalView.UrlTapHandler { ctx, line, col ->
            val url = findUrlAt(line, col) ?: return@UrlTapHandler false
            openUrl(ctx, url)
            true
        }
    }

    /** Returns the URL spanning [col] inside [line], stripping trailing punctuation. */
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
