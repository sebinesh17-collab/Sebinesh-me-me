package com.example.engine.monitoring

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import java.io.RandomAccessFile

data class SystemTelemetrySnapshot(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val usedRamMb: Long,
    val appHeapUsedMb: Long,
    val appNativeHeapMb: Long,
    val totalStorageMb: Long,
    val freeStorageMb: Long,
    val cpuCores: Int,
    val cpuUsageEstimatePercent: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempCelsius: Float,
    val thermalLabel: String,
    val networkStatus: String,
    val nnapiSupported: Boolean,
    val supportedAbis: String,
    val timestamp: Long = System.currentTimeMillis()
)

object SystemMonitor {
    private var lastCpuTotal: Long = 0L
    private var lastCpuIdle: Long = 0L

    fun capture(context: Context): SystemTelemetrySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)

        val rt = Runtime.getRuntime()
        val appHeapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val appNativeHeapMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)

        val statFs = StatFs(context.filesDir.absolutePath)
        val totalStorageMb = (statFs.blockCountLong * statFs.blockSizeLong) / (1024L * 1024L)
        val freeStorageMb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024L * 1024L)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = tempTenths / 10f

        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                else -> "Elevated"
            }
        } else {
            "API <29"
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val netCaps = cm.getNetworkCapabilities(cm.activeNetwork)
        val networkStatus = when {
            netCaps == null -> "Offline"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular Connected"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet Connected"
            else -> "Online"
        }

        val cpuPct = readProcStatCpuPercent() ?: estimateJvmLoadPercent()

        return SystemTelemetrySnapshot(
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            usedRamMb = usedRamMb,
            appHeapUsedMb = appHeapUsedMb,
            appNativeHeapMb = appNativeHeapMb,
            totalStorageMb = totalStorageMb,
            freeStorageMb = freeStorageMb,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            cpuUsageEstimatePercent = cpuPct,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempCelsius = batteryTempC,
            thermalLabel = thermalLabel,
            networkStatus = networkStatus,
            nnapiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1,
            supportedAbis = Build.SUPPORTED_ABIS.joinToString(", ")
        )
    }

    private fun readProcStatCpuPercent(): Float? {
        return try {
            RandomAccessFile("/proc/stat", "r").use { raf ->
                val line = raf.readLine() ?: return null
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 5) return null
                val user = parts[1].toLong()
                val nice = parts[2].toLong()
                val sys = parts[3].toLong()
                val idle = parts[4].toLong()
                val total = user + nice + sys + idle
                val diffTotal = total - lastCpuTotal
                val diffIdle = idle - lastCpuIdle
                lastCpuTotal = total
                lastCpuIdle = idle
                if (diffTotal <= 0L) return null
                (((diffTotal - diffIdle).toFloat() / diffTotal.toFloat()) * 100f).coerceIn(0f, 100f)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun estimateJvmLoadPercent(): Float {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()).toFloat()
        val max = rt.maxMemory().toFloat().coerceAtLeast(1f)
        return ((used / max) * 100f).coerceIn(1f, 99f)
    }
}
