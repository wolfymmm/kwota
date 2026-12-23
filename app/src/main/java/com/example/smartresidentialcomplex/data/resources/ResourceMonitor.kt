package com.example.smartresidentialcomplex.data.resources

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class MemoryUsage(val usedMb: Long = 0, val totalMb: Long = 0) {
    val percent: Float get() = ResourceMath.percent(usedMb, totalMb)
}

data class StorageUsage(val usedMb: Long = 0, val totalMb: Long = 0) {
    val percent: Float get() = ResourceMath.percent(usedMb, totalMb)
    val freeGb: Double get() = (totalMb - usedMb) / 1024.0
}

data class BatteryUsage(
    val percent: Float = 0f,
    val temperatureCelsius: Float = 0f,
    val isCharging: Boolean = false
)

data class ResourceSnapshot(
    val appCpuPercent: Float = 0f,
    val memory: MemoryUsage = MemoryUsage(),
    val battery: BatteryUsage = BatteryUsage(),
    val storage: StorageUsage = StorageUsage(),
    val downloadKbps: Float = 0f,
    val uploadKbps: Float = 0f
)

enum class ResourceLevel(val label: String) {
    NORMAL("Норма"),
    ELEVATED("Підвищене"),
    CRITICAL("Критичне")
}

/** Обчислення без залежностей від Android, перевіряються юніт-тестами. */
object ResourceMath {
    fun percent(used: Long, total: Long): Float =
        if (total <= 0) 0f else (used * 100f / total).coerceIn(0f, 100f)

    /** Частка процесорного часу застосунку відносно всіх ядер. */
    fun cpuPercent(cpuDeltaMs: Long, wallDeltaMs: Long, cores: Int): Float =
        if (wallDeltaMs <= 0 || cores <= 0) 0f
        else (cpuDeltaMs * 100f / (wallDeltaMs * cores)).coerceIn(0f, 100f)

    fun kilobitsPerSecond(bytesDelta: Long, wallDeltaMs: Long): Float =
        if (wallDeltaMs <= 0 || bytesDelta <= 0) 0f else bytesDelta * 8f / wallDeltaMs

    fun level(percent: Float): ResourceLevel = when {
        percent >= 90f -> ResourceLevel.CRITICAL
        percent >= 70f -> ResourceLevel.ELEVATED
        else -> ResourceLevel.NORMAL
    }

    /** Для батареї критичним є низький, а не високий рівень. */
    fun batteryLevel(percent: Float, isCharging: Boolean): ResourceLevel = when {
        isCharging || percent > 30f -> ResourceLevel.NORMAL
        percent > 15f -> ResourceLevel.ELEVATED
        else -> ResourceLevel.CRITICAL
    }
}

/**
 * Моніторинг ресурсів пристрою (Завдання 26).
 *
 * Починаючи з Android 8 системний /proc/stat недоступний звичайним застосункам,
 * тому CPU вимірюється для власного процесу через Process.getElapsedCpuTime().
 */
class ResourceMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val cores = Runtime.getRuntime().availableProcessors()

    fun observe(intervalMs: Long): Flow<ResourceSnapshot> = flow {
        var lastWall = SystemClock.elapsedRealtime()
        var lastCpu = Process.getElapsedCpuTime()
        var lastRx = TrafficStats.getTotalRxBytes()
        var lastTx = TrafficStats.getTotalTxBytes()
        while (true) {
            delay(intervalMs)
            val wall = SystemClock.elapsedRealtime()
            val cpu = Process.getElapsedCpuTime()
            val rx = TrafficStats.getTotalRxBytes()
            val tx = TrafficStats.getTotalTxBytes()
            val elapsed = wall - lastWall

            // Незалежні джерела опитуються паралельно, не блокуючи головний потік
            val snapshot = coroutineScope {
                val memory = async { readMemory() }
                val battery = async { readBattery() }
                val storage = async(Dispatchers.IO) { readStorage() }
                ResourceSnapshot(
                    appCpuPercent = ResourceMath.cpuPercent(cpu - lastCpu, elapsed, cores),
                    memory = memory.await(),
                    battery = battery.await(),
                    storage = storage.await(),
                    downloadKbps = ResourceMath.kilobitsPerSecond(rx - lastRx, elapsed),
                    uploadKbps = ResourceMath.kilobitsPerSecond(tx - lastTx, elapsed)
                )
            }
            lastWall = wall; lastCpu = cpu; lastRx = rx; lastTx = tx
            emit(snapshot)
        }
    }.flowOn(Dispatchers.Default)

    private fun readMemory(): MemoryUsage {
        val info = ActivityManager.MemoryInfo()
        (appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return MemoryUsage((info.totalMem - info.availMem) / BYTES_IN_MB, info.totalMem / BYTES_IN_MB)
    }

    private fun readBattery(): BatteryUsage {
        // ACTION_BATTERY_CHANGED є «липким», тому приймач реєструвати не потрібно
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatteryUsage()
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0).toLong()
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).toLong()
        return BatteryUsage(
            percent = ResourceMath.percent(level, scale),
            temperatureCelsius = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
            isCharging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        )
    }

    private fun readStorage(): StorageUsage {
        val stat = StatFs(appContext.filesDir.path)
        return StorageUsage((stat.totalBytes - stat.availableBytes) / BYTES_IN_MB, stat.totalBytes / BYTES_IN_MB)
    }

    private companion object {
        const val BYTES_IN_MB = 1024L * 1024L
    }
}
