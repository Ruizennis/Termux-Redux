package com.termux.redux

import android.content.Context
import android.content.SharedPreferences

object ReduxPrefs {
    private const val PREF_NAME = "termux_redux_prefs"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var themeMode: String = "system"
    var useOled: Boolean = false
    var extraKeyUseMonet: Boolean = true
    var extraKeyActiveColor: Int = 0xFF22D3EE.toInt()
    var extraKeyBgOnly: Boolean = false
    var showFRow: Boolean = false
    var highlightLinks: Boolean = true
    var linkColorHex: String = "#64B5F6"

    // Centralized opt-in logging (all default false)
    var logDebPatches: Boolean = false
    var logAppEvents: Boolean = false
    var logTerminalIo: Boolean = false
    var disableAllLogs: Boolean = true
    val anyLogsEnabled: Boolean
        get() = logDebPatches || logAppEvents || logTerminalIo

    // Settings UX
    var expertMode: Boolean = false
    var motionBlurEnabled: Boolean = false
    var motionBlurStrength: Float = 8f
    var motionBlurThreshold: Float = 1400f

    var useDynamicColors: Boolean = true
    var accentPreset: String = "teal"

    var bgWallpaperMode: Boolean = true
    var bgImagePath: String = ""
    var bgOpacity: Float = 0.85f
    var bgDim: Float = 0.35f
    var bgBlurDp: Float = 0f

    var borderColorHex: String = "#0E637B"
    var borderAlpha: Float = 0.0f
    var borderThicknessDp: Float = 0f

    var osc52Enabled: Boolean = true
    var githubRepo: String = "Ruizennis/Termux-Redux"
    var githubPat: String = ""
    var selectedAppIcon: String = "othala"
    var hideStatusBar: Boolean = false
    var hideNavBar: Boolean = false
    var doubleBackToExit: Boolean = false
    var setupCompleted: Boolean = false
    var apkInstallerMode: String = "default"
    var apkInstallerPackage: String = ""

    fun load(context: Context) {
        val p = prefs(context)
        themeMode = p.getString("theme_mode", "system") ?: "system"
        useOled = p.getBoolean("use_oled", false)
        extraKeyUseMonet = p.getBoolean("extra_key_use_monet", true)
        extraKeyActiveColor = p.getInt("extra_key_active_color", 0xFF22D3EE.toInt())
        extraKeyBgOnly = p.getBoolean("extra_key_bg_only", false)
        showFRow = p.getBoolean("show_f_row", false)
        com.termux.shared.termux.extrakeys.ExtraKeysView.sActiveBgOnly = extraKeyBgOnly
        com.termux.shared.termux.extrakeys.ExtraKeysView.sActiveTextColorOverride =
            if (extraKeyUseMonet && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                context.getColor(android.R.color.system_accent1_400)
            } else {
                extraKeyActiveColor
            }
        highlightLinks = p.getBoolean("highlight_links", true)
        linkColorHex = p.getString("link_color_hex", "#64B5F6") ?: "#64B5F6"

        logDebPatches = p.getBoolean("log_deb_patches", false)
        logAppEvents = p.getBoolean("log_app_events", false)
        logTerminalIo = p.getBoolean("log_terminal_io", false)
        disableAllLogs = !anyLogsEnabled

        expertMode = p.getBoolean("expert_mode", false)
        motionBlurEnabled = p.getBoolean("motion_blur_enabled", false)
        motionBlurStrength = p.getFloat("motion_blur_strength", 8f)
        motionBlurThreshold = p.getFloat("motion_blur_threshold", 1400f)

        useDynamicColors = p.getBoolean("use_dynamic_colors", true)
        accentPreset = p.getString("accent_preset", "teal") ?: "teal"
        bgWallpaperMode = p.getBoolean("bg_wallpaper_mode", true)
        bgImagePath = p.getString("bg_image_path", "") ?: ""
        bgOpacity = p.getFloat("bg_opacity", 0.85f)
        bgDim = p.getFloat("bg_dim", 0.35f)
        bgBlurDp = p.getFloat("bg_blur_dp", 0f)
        borderColorHex = p.getString("border_color_hex", "#0E637B") ?: "#0E637B"
        borderAlpha = p.getFloat("border_alpha", 0.0f)
        borderThicknessDp = p.getFloat("border_thickness_dp", 0f)
        osc52Enabled = true
        githubRepo = p.getString("github_repo", "Ruizennis/Termux-Redux") ?: "Ruizennis/Termux-Redux"
        githubPat = p.getString("github_pat", "") ?: ""
        selectedAppIcon = p.getString("selected_app_icon", "othala") ?: "othala"
        hideStatusBar = p.getBoolean("hide_status_bar", false)
        hideNavBar = p.getBoolean("hide_nav_bar", false)
        doubleBackToExit = p.getBoolean("double_back_to_exit", false)
        setupCompleted = p.getBoolean("setup_completed", false)
        apkInstallerMode = p.getString("apk_installer_mode", "default") ?: "default"
        apkInstallerPackage = p.getString("apk_installer_package", "") ?: ""
    }

    fun save(context: Context, edit: SharedPreferences.Editor.() -> Unit) {
        prefs(context).edit().apply(edit).apply()
        load(context)
    }
}
