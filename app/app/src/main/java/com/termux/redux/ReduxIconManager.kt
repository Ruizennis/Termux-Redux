package com.termux.redux

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

data class ReduxIconOption(val key: String, val label: String, val aliasSuffix: String)

object ReduxIconManager {
    val options: List<ReduxIconOption> = listOf(
        ReduxIconOption("othala", "Othala Rune (Default)", ".ReduxIconOthala"),
        ReduxIconOption("dagaz", "Dagaz Rune", ".ReduxIconDagaz"),
        ReduxIconOption("classic", "Classic White (>_)", ".ReduxIconClassic"),
        ReduxIconOption("green", "Dark Green (>_)", ".ReduxIconGreen"),
    )

    fun setIcon(context: Context, key: String) {
        val pm = context.packageManager
        val pkg = context.packageName
        for (opt in options) {
            val state = if (opt.key == key) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(pkg, pkg + opt.aliasSuffix),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
        ReduxPrefs.save(context) { putString("selected_app_icon", key) }
    }

    fun labelFor(key: String): String =
        options.firstOrNull { it.key == key }?.label ?: "Othala Rune (Default)"
}
