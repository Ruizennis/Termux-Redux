package com.termux.redux

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.termux.R

data class ReduxIconOption(
    val key: String,
    val label: String,
    val aliasSuffix: String,
    val fgDrawableRes: Int,
)

object ReduxIconManager {
    val options: List<ReduxIconOption> = listOf(
        ReduxIconOption("othala", "Othala", ".ReduxIconOthala", R.drawable.ic_rune_othala_fg),
        ReduxIconOption("dagaz", "Dagaz", ".ReduxIconDagaz", R.drawable.ic_rune_dagaz_fg),
        ReduxIconOption("classic", "Classic", ".ReduxIconClassic", R.drawable.ic_foreground),
        ReduxIconOption("green", "Forest", ".ReduxIconGreen", R.drawable.ic_foreground_green),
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
                ComponentName(pkg, "com.termux" + opt.aliasSuffix),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
        ReduxPrefs.save(context) { putString("selected_app_icon", key) }
    }

    fun labelFor(key: String): String =
        options.firstOrNull { it.key == key }?.label ?: "Othala"
}
