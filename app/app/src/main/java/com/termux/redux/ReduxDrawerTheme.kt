package com.termux.redux

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.termux.R

object ReduxDrawerTheme {
    @JvmStatic
    fun isDark(activity: Activity): Boolean {
        ReduxPrefs.load(activity)
        val m = if (ReduxPrefs.themeMode == "oled") "dark" else ReduxPrefs.themeMode
        return when (m) {
            "dark" -> true
            "light" -> false
            else -> (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    @JvmStatic
    fun apply(activity: Activity) {
        ReduxPrefs.load(activity)
        val oled = ReduxPrefs.useOled || ReduxPrefs.themeMode == "oled"
        val dark = isDark(activity)
        val dm = activity.resources.displayMetrics
        val r24 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24f, dm)
        val r12 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, dm)
        val px1 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1f, dm).toInt()

        val bg = when {
            oled && dark -> Color.BLACK
            oled -> Color.WHITE
            dark -> Color.parseColor("#12161B")
            else -> Color.parseColor("#F6F9FC")
        }
        val stroke = when {
            oled && dark -> Color.parseColor("#2A2A2A")
            oled -> Color.parseColor("#E0E0E0")
            dark -> Color.parseColor("#262D36")
            else -> Color.parseColor("#D8E0E8")
        }
        val text = if (dark) Color.parseColor("#EDEDED") else Color.parseColor("#111827")
        val kbBg = when {
            oled && dark -> Color.parseColor("#141414")
            oled -> Color.parseColor("#F2F2F2")
            dark -> Color.parseColor("#1E242C")
            else -> Color.parseColor("#E7EDF3")
        }
        val newBg = when {
            oled && dark -> Color.parseColor("#262626")
            oled -> Color.parseColor("#E0E0E0")
            dark -> Color.parseColor("#2D3642")
            else -> Color.parseColor("#D5DEE8")
        }

        val drawer = activity.findViewById<ViewGroup>(R.id.left_drawer) ?: return
        drawer.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadii = floatArrayOf(0f, 0f, r24, r24, r24, r24, 0f, 0f)
            setStroke(px1, stroke)
        }
        (drawer.getChildAt(0) as? ViewGroup)?.let { h ->
            (h.getChildAt(0) as? TextView)?.setTextColor(text)
        }
        activity.findViewById<ImageButton>(R.id.settings_button)?.imageTintList = ColorStateList.valueOf(text)

        fun styleBtn(id: Int, fill: Int, border: Int?) {
            activity.findViewById<MaterialButton>(id)?.apply {
                elevation = 0f
                stateListAnimator = null
                setTextColor(text)
                backgroundTintList = null
                background = GradientDrawable().apply {
                    setColor(fill)
                    cornerRadius = r12
                    if (border != null) setStroke(px1, border)
                }
            }
        }
        styleBtn(R.id.toggle_keyboard_button, Color.TRANSPARENT, null)
        styleBtn(R.id.new_session_button, Color.TRANSPARENT, null)
    }
}
