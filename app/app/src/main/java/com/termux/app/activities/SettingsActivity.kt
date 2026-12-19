package com.termux.app.activities

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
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

    private fun showComposeSettings() {
        showingLegacy = false
        setContent {
            var themeMode by remember { mutableStateOf(ReduxPrefs.themeMode) }
            var dynamicColors by remember { mutableStateOf(ReduxPrefs.useDynamicColors) }
            var accent by remember { mutableStateOf(ReduxPrefs.accentPreset) }

            ReduxTheme(
                themeMode = themeMode,
                useDynamicColors = dynamicColors,
                accentPreset = accent,
            ) {
                val bgColor = MaterialTheme.colorScheme.background
                val dark = themeMode == "dark" ||
                    (themeMode == "system" &&
                        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                        android.content.res.Configuration.UI_MODE_NIGHT_YES)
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
                    },
                )
            }
        }
    }

    private fun openLegacyPreferences(section: String) {
        showingLegacy = true
        setContentView(R.layout.activity_settings)
        val dark = ReduxPrefs.themeMode == "dark" ||
            (ReduxPrefs.themeMode == "system" &&
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES)
        window.statusBarColor = if (dark) android.graphics.Color.parseColor("#0E1216") else android.graphics.Color.parseColor("#F8FAFC")
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
        AppCompatActivityUtils.setToolbar(this, com.termux.shared.R.id.toolbar)
        AppCompatActivityUtils.setShowBackButtonInActionBar(this, true)
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.settings, TermuxPreferencesFragment())
            .commit()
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
