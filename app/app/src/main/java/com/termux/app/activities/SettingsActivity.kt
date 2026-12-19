package com.termux.app.activities

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.termux.R
import com.termux.app.fragments.settings.TermuxPreferencesFragment
import com.termux.redux.ReduxPrefs
import com.termux.redux.ui.ReduxSettingsScreen
import com.termux.redux.ui.ReduxTheme

class SettingsActivity : AppCompatActivity() {

    private var showingLegacy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReduxPrefs.load(this)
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
        val fragment = when (section) {
            else -> TermuxPreferencesFragment()
        }
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.settings, fragment)
            .commit()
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
