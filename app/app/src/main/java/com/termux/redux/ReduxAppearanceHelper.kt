package com.termux.redux

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.termux.R
import java.io.File
import java.util.concurrent.Executors

object ReduxAppearanceHelper {
    private val decodeExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var cachedKey: String = ""
    @Volatile private var cachedBitmap: Bitmap? = null

    @JvmStatic
    fun applyWindowOnly(activity: Activity) {
        ReduxPrefs.load(activity)
        val hasImage = ReduxPrefs.bgImagePath.isNotEmpty() && File(ReduxPrefs.bgImagePath).exists()
        if (ReduxPrefs.bgWallpaperMode && !hasImage) {
            activity.window.setFormat(PixelFormat.TRANSLUCENT)
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            activity.window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    @JvmStatic
    fun apply(activity: Activity) {
        ReduxPrefs.load(activity)

        val window = activity.window
        val rootView = activity.findViewById<View>(R.id.activity_termux_root_view)
        val bgImageView = activity.findViewById<ImageView>(R.id.redux_bg_image)
        val borderView = activity.findViewById<View>(R.id.redux_border_overlay)
        val drawerLayout = activity.findViewById<View>(R.id.drawer_layout)
        val terminalView = activity.findViewById<View>(R.id.terminal_view)

        val bgFile = if (ReduxPrefs.bgImagePath.isNotEmpty()) File(ReduxPrefs.bgImagePath) else null
        val hasImage = bgFile != null && bgFile.exists()
        val useWallpaper = ReduxPrefs.bgWallpaperMode && !hasImage

        if (useWallpaper) {
            window.setFormat(PixelFormat.TRANSLUCENT)
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val scrimAlpha = (ReduxPrefs.bgDim * 255).toInt().coerceIn(0, 255)
            rootView?.setBackgroundColor(Color.argb(scrimAlpha, 0, 0, 0))
            drawerLayout?.setBackgroundColor(Color.TRANSPARENT)
            terminalView?.setBackgroundColor(Color.TRANSPARENT)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            rootView?.setBackgroundColor(Color.BLACK)
            if (hasImage) {
                drawerLayout?.setBackgroundColor(Color.TRANSPARENT)
                terminalView?.setBackgroundColor(Color.TRANSPARENT)
            }
        }

        // Keep text and selection razor sharp
        terminalView?.alpha = 1f

        // Async cached background image decode + downsample
        if (bgImageView != null) {
            if (hasImage && bgFile != null) {
                val dimAlpha = (ReduxPrefs.bgDim * 255).toInt().coerceIn(0, 255)
                bgImageView.setColorFilter(Color.argb(dimAlpha, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
                bgImageView.alpha = ReduxPrefs.bgOpacity.coerceIn(0.1f, 1f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val px = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        ReduxPrefs.bgBlurDp,
                        activity.resources.displayMetrics,
                    )
                    bgImageView.setRenderEffect(
                        if (px > 0.5f) RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP) else null
                    )
                }
                bgImageView.visibility = View.VISIBLE

                val key = "${bgFile.absolutePath}:${bgFile.lastModified()}"
                if (key == cachedKey && cachedBitmap != null) {
                    bgImageView.setImageBitmap(cachedBitmap)
                } else {
                    val reqW = activity.resources.displayMetrics.widthPixels.coerceAtLeast(1)
                    val reqH = activity.resources.displayMetrics.heightPixels.coerceAtLeast(1)
                    decodeExecutor.execute {
                        val bmp = decodeSampled(bgFile.absolutePath, reqW, reqH)
                        cachedKey = key
                        cachedBitmap = bmp
                        bgImageView.post {
                            if (bmp != null) bgImageView.setImageBitmap(bmp)
                        }
                    }
                }
            } else {
                bgImageView.setImageDrawable(null)
                bgImageView.visibility = View.GONE
            }
        }

        // Fullscreen / System bars
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (ReduxPrefs.hideStatusBar) controller.hide(WindowInsetsCompat.Type.statusBars())
        else controller.show(WindowInsetsCompat.Type.statusBars())
        if (ReduxPrefs.hideNavBar) controller.hide(WindowInsetsCompat.Type.navigationBars())
        else controller.show(WindowInsetsCompat.Type.navigationBars())

        // Custom border overlay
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

    private fun decodeSampled(path: String, reqW: Int, reqH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        val (w, h) = opts.outWidth to opts.outHeight
        if (h > reqH || w > reqW) {
            val halfH = h / 2
            val halfW = w / 2
            while ((halfH / sample) >= reqH && (halfW / sample) >= reqW) {
                sample *= 2
            }
        }
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        })
    }
}
