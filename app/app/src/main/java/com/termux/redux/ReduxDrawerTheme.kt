package com.termux.redux

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.termux.R

object ReduxDrawerTheme {
    @JvmStatic
    fun isDark(activity: Activity): Boolean {
        ReduxPrefs.prefs(activity)
        return when (ReduxPrefs.themeMode) {
            "dark", "oled" -> true
            "light" -> false
            else -> (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    @JvmStatic
    fun apply(activity: Activity) {
        ReduxPrefs.prefs(activity)
        val isOled = ReduxPrefs.themeMode == "oled"
        val dark = isDark(activity)
        val bg = when {
            isOled -> Color.BLACK
            dark -> Color.parseColor("#12161B")
            else -> Color.parseColor("#F6F9FC")
        }
        val stroke = if (isOled) Color.parseColor("#26FFFFFF") else if (dark) Color.parseColor("#1FFFFFFF") else Color.parseColor("#1F000000")
        val text = if (dark) Color.parseColor("#E6FFFFFF") else Color.parseColor("#111827")
        val btnBg = if (isOled) Color.parseColor("#141414") else if (dark) Color.parseColor("#1FFFFFFF") else Color.parseColor("#14000000")
        val r = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24f, activity.resources.displayMetrics)
        val drawer = activity.findViewById<ViewGroup>(R.id.left_drawer) ?: return
        drawer.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
            setStroke(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1f, activity.resources.displayMetrics).toInt(), stroke)
        }
        (drawer.getChildAt(0) as? ViewGroup)?.let { header ->
            (header.getChildAt(0) as? TextView)?.setTextColor(text)
        }
        activity.findViewById<ImageButton>(R.id.settings_button)?.imageTintList = ColorStateList.valueOf(text)
        activity.findViewById<MaterialButton>(R.id.toggle_keyboard_button)?.apply {
            setTextColor(text)
            backgroundTintList = ColorStateList.valueOf(btnBg)
            strokeColor = ColorStateList.valueOf(stroke)
        }
        activity.findViewById<MaterialButton>(R.id.new_session_button)?.apply {
            setTextColor(if (dark) Color.WHITE else Color.parseColor("#111827"))
            backgroundTintList = ColorStateList.valueOf(if (isOled) Color.parseColor("#262626") else if (dark) Color.parseColor("#33FFFFFF") else Color.parseColor("#24000000"))
        }
    }
}
