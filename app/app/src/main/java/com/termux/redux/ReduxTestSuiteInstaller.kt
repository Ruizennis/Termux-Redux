package com.termux.redux

import android.content.Context
import java.io.File

object ReduxTestSuiteInstaller {
    fun installIfTestBuild(context: Context) {
        if (!context.packageName.endsWith("T")) return
        val prefs = context.getSharedPreferences("redux_test_suite", Context.MODE_PRIVATE)
        val ver = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode
        } catch (_: Throwable) { 0 }
        if (prefs.getInt("unpacked_ver", -1) == ver) return
        val homeDir = File(context.filesDir, "home")
        val target = File(homeDir, "TESTS")
        try {
            copyAssetDir(context, "tests", target)
            prefs.edit().putInt("unpacked_ver", ver).apply()
        } catch (_: Throwable) {
            // Leave unmarked so next launch can retry if bootstrap wasn't ready
        }
    }

    private fun copyAssetDir(context: Context, assetPath: String, outDir: File) {
        val entries = context.assets.list(assetPath) ?: return
        if (entries.isEmpty()) return
        outDir.mkdirs()
        for (name in entries) {
            val childAsset = "$assetPath/$name"
            val sub = context.assets.list(childAsset)
            val outFile = File(outDir, name)
            if (sub != null && sub.isNotEmpty()) {
                copyAssetDir(context, childAsset, outFile)
            } else {
                context.assets.open(childAsset).use { inp ->
                    outFile.outputStream().use { out -> inp.copyTo(out) }
                }
                if (name.endsWith(".sh")) outFile.setExecutable(true, false)
            }
        }
    }
}
