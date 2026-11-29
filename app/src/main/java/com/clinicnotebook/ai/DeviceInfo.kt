package com.clinicnotebook.ai

import android.app.ActivityManager
import android.content.Context
import kotlin.math.ceil

object DeviceInfo {
    /**
     * RAM as advertised (8 GB, 6 GB…). Android reports a little less than the advertised amount
     * because part is reserved by the system, so round up.
     */
    fun advertisedRamGb(context: Context): Int {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return ceil(info.totalMem / 1_073_741_824.0).toInt()
    }
}
