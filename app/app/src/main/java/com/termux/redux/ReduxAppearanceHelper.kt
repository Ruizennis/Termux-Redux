package com.termux.redux

import android.app.Activity
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.termux.R
import java.io.File

object ReduxAppearanceHelper {
    @JvmStatic
    fun apply(activity: Activity) {
        ReduxPrefs.load(activity)

        val window = activity.window
        val rootView = activity.findViewById<View>(R.id.activity_termux_root_view)
        val bgImageView = activity.findViewById<ImageView>(R.id.redux_bg_image)
        val borderView = activity.findViewById<View>(R.id.redux_border_overlay)
        val drawerLayout = activity.findViewById<View>(R.id.drawer_layout)
        val terminalView = activity.findViewById<View>(R.id.terminal_view)

        val hasImage = ReduxPrefs.bgImagePath.isNotEmpty() && File(ReduxPrefs.bgImagePath).exists()
        val useWallpaper = ReduxPrefs.bgWallpaperMode && !hasImage

        if (useWallpaper) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            rootView?.setBackgroundColor(Color.argb((ReduxPrefs.bgDim * 255).toInt().coerceIn(0, 255), 0, 0, 0))
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            rootView?.setBackgroundColor(Color.BLACK)
        }

        // Background image + dim + Android 12+ blur
        if (bgImageView != null) {
            if (hasImage) {
                val bmp = BitmapFactory.decodeFile(ReduxPrefs.bgImagePath)
                if (bmp != null) {
                    bgImageView.setImageBitmap(bmp)
                    val dimAlpha = (ReduxPrefs.bgDim * 255).toInt().coerceIn(0, 255)
                    bgImageView.setColorFilter(Color.argb(dimAlpha, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val px = TypedValue.applyDimension(
                            TypedValue.COMPLEX_UNIT_DIP,
                            ReduxPrefs.bgBlurDp,
                            activity.resources.displayMetrics,
                        )
                        if (px > 0.5f) {
                            bgImageView.setRenderEffect(
                                RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP)
                            )
                        } else {
                            bgImageView.setRenderEffect(null)
                        }
                    }
                    bgImageView.visibility = View.VISIBLE
                } else {
                    bgImageView.visibility = View.GONE
                }
            } else {
                bgImageView.setImageDrawable(null)
                bgImageView.visibility = View.GONE
            }
        }

        // Keep drawer transparent when showing image or wallpaper
        if (hasImage || useWallpaper) {
            drawerLayout?.setBackgroundColor(Color.TRANSPARENT)
            terminalView?.alpha = ReduxPrefs.bgOpacity.coerceIn(0.15f, 1f)
        } else {
            terminalView?.alpha = 1f
        }

        // Custom colored border overlay (brought to front above DrawerLayout)
        if (borderView != null) {
            if (ReduxPrefs.borderThicknessDp > 0f && ReduxPrefs.borderAlpha > 0f) {
                val rawColor = runCatching { Color.parseColor(ReduxPrefs.borderColorHex) }.getOrDefault(0xFF0E637B.toInt())
                val a = (ReduxPrefs.borderAlpha * 255).toInt().coerceIn(0, 255)
                val borderColor = Color.argb(a, Color.red(rawColor), Color.green(rawColor), Color.blue(rawColor))
                val strokePx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    ReduxPrefs.borderThicknessDp,
                    activity.resources.displayMetrics,
                ).toInt().coerceAtLeast(1)
                borderView.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.TRANSPARENT)
                    setStroke(strokePx, borderColor)
                }
                borderView.visibility = View.VISIBLE
                borderView.bringToFront()
            } else {
                borderView.visibility = View.GONE
            }
        }
    }
}
