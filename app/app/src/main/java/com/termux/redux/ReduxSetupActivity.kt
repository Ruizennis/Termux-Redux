package com.termux.redux

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.termux.app.TermuxActivity
import com.termux.redux.ui.ReduxSetupScreen
import com.termux.redux.ui.ReduxTheme
import com.termux.shared.termux.TermuxConstants
import java.io.File

class ReduxSetupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReduxPrefs.load(this)
        setContent {
            ReduxTheme(
                themeMode = ReduxPrefs.themeMode,
                useDynamicColors = ReduxPrefs.useDynamicColors,
                accentPreset = ReduxPrefs.accentPreset,
            ) {
                val bg = MaterialTheme.colorScheme.background
                val dark = ReduxPrefs.themeMode == "dark" ||
                    (ReduxPrefs.themeMode == "system" &&
                        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES)
                SideEffect {
                    window.statusBarColor = bg.toArgb()
                    window.navigationBarColor = bg.toArgb()
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                ReduxSetupScreen(onDone = {
                    seedDefaultProperties()
                    ReduxPrefs.save(this@ReduxSetupActivity) { putBoolean("setup_completed", true) }
                    startActivity(Intent(this@ReduxSetupActivity, TermuxActivity::class.java))
                    finish()
                })
            }
        }
    }

    private fun seedDefaultProperties() {
        runCatching {
            val dir = File(TermuxConstants.TERMUX_DATA_HOME_DIR_PATH)
            dir.mkdirs()
            val props = File(dir, "termux.properties")
            if (!props.exists()) {
                val lines = listOf(
                    "volume-keys = volume",
                    "extra-keys = [['ESC','DRAWER','SCROLL','HOME','UP','END','PGUP'],['TAB','CTRL','ALT','LEFT','DOWN','RIGHT','PGDN']]"
                )
                props.writeText(lines.joinToString(System.lineSeparator(), postfix = System.lineSeparator()))
            }
        }
    }
}
