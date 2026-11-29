package com.seerflix.tv.core.tv

import android.app.ActivityManager
import android.content.Context

/**
 * Rough hardware class of this box, used to pick the default for Lite mode.
 *
 * Budget Google TV / Android TV sticks (onn. 4K, Chromecast with Google TV HD, most Fire-OS-class
 * Amlogic boxes) ship with 1.5–2 GB of RAM, a quad-core Cortex-A35/A55 and a Mali-G31-class GPU.
 * On those, the extras that keep a second decoder or extra layers busy while browsing (trailer
 * previews, theme songs, focus zoom animations) are what makes the remote feel sluggish.
 */
object DevicePerformance {
    /** Devices at or under this much RAM are treated as low-end (2 GB sticks report ~1.8–2.0 GB). */
    private const val LOW_END_TOTAL_RAM_BYTES = 2_600L * 1024 * 1024

    @Volatile
    var isLowEnd: Boolean = false
        private set

    fun init(context: Context) {
        isLowEnd = runCatching { detect(context) }.getOrDefault(false)
    }

    internal fun classify(isLowRamDevice: Boolean, totalRamBytes: Long, cpuCores: Int): Boolean =
        isLowRamDevice ||
            (totalRamBytes in 1..LOW_END_TOTAL_RAM_BYTES) ||
            cpuCores in 1..2

    private fun detect(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return classify(am.isLowRamDevice, info.totalMem, Runtime.getRuntime().availableProcessors())
    }
}
