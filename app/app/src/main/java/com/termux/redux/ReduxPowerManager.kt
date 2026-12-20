package com.termux.redux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import java.util.concurrent.atomic.AtomicInteger

object ReduxPowerManager {
    private const val MIN_BATTERY_PCT = 20
    private const val MAX_HOLD_MS = 30 * 60 * 1000L

    private val activeJobs = AtomicInteger(0)
    private var appContext: Context? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var batteryReceiver: BroadcastReceiver? = null

    fun init(ctx: Context) {
        if (appContext == null) appContext = ctx.applicationContext
    }

    fun beginJob(ctx: Context) {
        init(ctx)
        val app = appContext ?: return
        activeJobs.incrementAndGet()
        registerReceiver(app)
        syncWakeLock(app)
    }

    fun endJob(ctx: Context) {
        init(ctx)
        val app = appContext ?: return
        if (activeJobs.decrementAndGet() <= 0) {
            activeJobs.set(0)
            releaseWakeLock()
            unregisterReceiver(app)
        }
    }

    fun releaseAll() {
        val app = appContext
        activeJobs.set(0)
        releaseWakeLock()
        if (app != null) unregisterReceiver(app)
    }

    private fun shouldBlock(app: Context): Boolean {
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isPowerSaveMode == true) return true
        val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (charging) return false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return false
        return (level * 100 / scale) < MIN_BATTERY_PCT
    }

    @Synchronized
    private fun syncWakeLock(app: Context) {
        if (activeJobs.get() <= 0 || shouldBlock(app)) {
            releaseWakeLock()
            return
        }
        val wl = wakeLock ?: (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${app.packageName}:active_job")
            ?.apply { setReferenceCounted(false) }
            ?.also { wakeLock = it }
        if (wl != null && !wl.isHeld) wl.acquire(MAX_HOLD_MS)
    }

    @Synchronized
    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {}
    }

    private fun registerReceiver(app: Context) {
        if (batteryReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                syncWakeLock(app)
            }
        }
        batteryReceiver = r
        runCatching { app.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    }

    private fun unregisterReceiver(app: Context) {
        val r = batteryReceiver ?: return
        batteryReceiver = null
        runCatching { app.unregisterReceiver(r) }
    }
}
