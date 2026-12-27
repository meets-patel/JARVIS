package com.meetpatel.jarvis.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import java.io.File

data class DeviceSnapshot(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val socInfo: String,
    val abis: String,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempC: Float,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemory: Boolean,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val thermalStatus: Int,
    val thermalLabel: String,
    val isPowerSaveMode: Boolean
)

object DeviceInfoHelper {

    fun getSnapshot(context: Context): DeviceSnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = tempTenths / 10f

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val statFs = try {
            StatFs(context.filesDir.absolutePath)
        } catch (_: Exception) {
            StatFs(Environment.getDataDirectory().absolutePath)
        }
        val freeStorageMb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024L * 1024L)
        val totalStorageMb = (statFs.blockCountLong * statFs.blockSizeLong) / (1024L * 1024L)

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermalStatus = powerManager.currentThermalStatus
        val thermalLabel = when (thermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Nominal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> "Unknown"
        }

        val socInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}".trim()
        } else {
            Build.HARDWARE
        }

        return DeviceSnapshot(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            socInfo = socInfo.ifBlank { Build.HARDWARE },
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempC = batteryTempC,
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availableRamMb = memInfo.availMem / (1024L * 1024L),
            isLowMemory = memInfo.lowMemory,
            freeStorageMb = freeStorageMb,
            totalStorageMb = totalStorageMb,
            thermalStatus = thermalStatus,
            thermalLabel = thermalLabel,
            isPowerSaveMode = powerManager.isPowerSaveMode
        )
    }

    fun getAvailableBytes(dir: File): Long {
        return try {
            dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (_: Exception) {
            0L
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(java.util.Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDeviceSummary(snapshot: DeviceSnapshot): String {
        val charge = if (snapshot.isCharging) "charging" else "on battery"
        return "${snapshot.manufacturer} ${snapshot.model} running Android ${snapshot.androidVersion} (API ${snapshot.sdkInt}). " +
            "SoC: ${snapshot.socInfo}. ABI: ${snapshot.abis}. " +
            "Battery: ${snapshot.batteryPercent}% ($charge, ${snapshot.batteryTempC}°C). " +
            "RAM: ${snapshot.availableRamMb} MB free of ${snapshot.totalRamMb} MB. " +
            "Storage: ${snapshot.freeStorageMb / 1024} GB free. Thermal state: ${snapshot.thermalLabel}."
    }

    fun recommendedCpuThreads(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        // Dimensity 7200 has 2 performance (A715) + 6 efficiency (A510) cores.
        // Using 4 threads balances speed vs thermal throttling on Android.
        return when {
            cores >= 8 -> 4
            cores >= 6 -> 4
            cores >= 4 -> 2
            else -> 2
        }
    }
}
