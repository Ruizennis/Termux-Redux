package com.termux.app.activities

import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.termux.R
import com.termux.app.fragments.settings.TermuxPreferencesFragment
import com.termux.redux.ReduxPrefs
import com.termux.redux.ui.ReduxSettingsScreen
import com.termux.redux.ui.ReduxTheme
import com.termux.shared.activity.media.AppCompatActivityUtils

class SettingsActivity : AppCompatActivity() {

    private var showingLegacy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReduxPrefs.load(this)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        showComposeSettings()
    }

    private fun isDarkMode(): Boolean =
        ReduxPrefs.themeMode == "dark" ||
            (ReduxPrefs.themeMode == "system" &&
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES)

    private fun showComposeSettings() {
        showingLegacy = false
        setContent {
            var themeMode by remember { mutableStateOf(if (ReduxPrefs.useOled && ReduxPrefs.themeMode == "dark") "oled" else ReduxPrefs.themeMode) }
            var dynamicColors by remember { mutableStateOf(ReduxPrefs.useDynamicColors) }
            var accent by remember { mutableStateOf(ReduxPrefs.accentPreset) }
            var oled by remember { mutableStateOf(ReduxPrefs.useOled) }

            ReduxTheme(
                themeMode = themeMode,
                useDynamicColors = dynamicColors,
                accentPreset = accent,
                useOled = oled,
            ) {
                val bgColor = MaterialTheme.colorScheme.background
                val dark = isDarkMode()
                SideEffect {
                    window.statusBarColor = bgColor.toArgb()
                    window.navigationBarColor = bgColor.toArgb()
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                ReduxSettingsScreen(
                    onBack = { finish() },
                    onOpenLegacySection = { section -> openLegacyPreferences(section) },
                    onThemeChanged = { m, d, a ->
                        themeMode = m
                        dynamicColors = d
                        accent = a
                        oled = ReduxPrefs.useOled
                    },
                )
            }
        }
    }

    private fun openLegacyPreferences(section: String) {
        showingLegacy = true
        delegate.localNightMode = if (isDarkMode()) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        setContentView(R.layout.activity_settings)
        val dark = isDarkMode()
        ReduxPrefs.load(this)
        val bg = if (dark) (if (ReduxPrefs.useOled) Color.BLACK else Color.parseColor("#0E1216")) else Color.parseColor("#F8FAFC")
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
        val fg = if (dark) Color.WHITE else Color.parseColor("#111827")
        window.statusBarColor = bg
        window.navigationBarColor = bg
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        AppCompatActivityUtils.setToolbar(this, com.termux.shared.R.id.toolbar)
        AppCompatActivityUtils.setShowBackButtonInActionBar(this, true)
        findViewById<Toolbar>(com.termux.shared.R.id.toolbar)?.apply {
            setBackgroundColor(bg)
            setTitleTextColor(fg)
            navigationIcon?.setTint(fg)
        }
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.settings, TermuxPreferencesFragment())
            .commitNow()
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.slide_out_right)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.slide_out_right)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (showingLegacy) {
            if (supportFragmentManager.backStackEntryCount > 0) {
                supportFragmentManager.popBackStack()
            } else {
                showComposeSettings()
            }
        } else {
            super.onBackPressed()
        }
    }
}
