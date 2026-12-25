package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class DesktopBatterySaverMode(val label: String) {
    OFF("Off"),
    AUTO("Auto (On Battery)"),
    ON("Always On")
}

data class DesktopPowerStatus(
    val onBattery: Boolean = false,
    val batteryPercent: Int? = null,
    val isDetected: Boolean = false
)

/**
 * Pure-JVM cross-platform power & battery saver helper (Windows, macOS, Linux).
 * Low-overhead: only queries OS power state when explicitly requested (e.g. Auto mode, cached 2m).
 */
object DesktopPowerManager {
    @Volatile
    private var cachedStatus: DesktopPowerStatus = DesktopPowerStatus()
    @Volatile
    private var lastCheckMs: Long = 0L
    private const val CACHE_TTL_MS = 120_000L

    fun isBatterySaverActive(
        mode: DesktopBatterySaverMode,
        powerStatus: DesktopPowerStatus,
        lowBatteryThreshold: Int = 25
    ): Boolean = when (mode) {
        DesktopBatterySaverMode.ON -> true
        DesktopBatterySaverMode.OFF -> false
        DesktopBatterySaverMode.AUTO -> powerStatus.onBattery || (powerStatus.batteryPercent != null && powerStatus.batteryPercent <= lowBatteryThreshold)
    }

    /**
     * Parses `pmset -g batt` output from macOS.
     */
    fun parseMacPmset(output: String): DesktopPowerStatus {
        if (output.isBlank()) return DesktopPowerStatus()
        val onBattery = output.contains("Battery Power", ignoreCase = true) ||
            output.contains("discharging", ignoreCase = true)
        val pct = Regex("(\\d{1,3})%").find(output)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100)
        return DesktopPowerStatus(
            onBattery = onBattery,
            batteryPercent = pct,
            isDetected = pct != null || output.contains("AC Power", ignoreCase = true) || output.contains("Battery Power", ignoreCase = true)
        )
    }

    /**
     * Parses Windows PowerShell `Win32_Battery` CSV/text output (`status,percent`).
     * In CIM Win32_Battery, BatteryStatus == 1 means discharging (on battery); 2 = AC/plugged in.
     */
    fun parseWindowsBattery(output: String): DesktopPowerStatus {
        val line = output.lineSequence().map { it.trim() }.firstOrNull { it.contains(",") } ?: return DesktopPowerStatus()
        val parts = line.split(",")
        val statusCode = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val pct = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 100)
        if (statusCode == null && pct == null) return DesktopPowerStatus()
        return DesktopPowerStatus(
            onBattery = statusCode == 1,
            batteryPercent = pct,
            isDetected = true
        )
    }

    suspend fun detectPowerStatus(forceRefresh: Boolean = false): DesktopPowerStatus = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && lastCheckMs > 0L && now - lastCheckMs < CACHE_TTL_MS) {
            return@withContext cachedStatus
        }
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        val detected = when {
            os.contains("win") -> queryWindows()
            os.contains("mac") || os.contains("darwin") -> queryMac()
            else -> queryLinux()
        }
        cachedStatus = detected
        lastCheckMs = now
        detected
    }

    private fun queryWindows(): DesktopPowerStatus = runCatching {
        val proc = ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-WindowStyle",
            "Hidden",
            "-Command",
            "\$b = Get-CimInstance -ClassName Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1; if (\$b) { \"\$(\$b.BatteryStatus),\$(\$b.EstimatedChargeRemaining)\" }"
        ).redirectErrorStream(true).start()
        val finished = proc.waitFor(4, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return@runCatching DesktopPowerStatus()
        }
        val out = proc.inputStream.bufferedReader().use { it.readText() }
        parseWindowsBattery(out)
    }.getOrDefault(DesktopPowerStatus())

    private fun queryMac(): DesktopPowerStatus = runCatching {
        val proc = ProcessBuilder("pmset", "-g", "batt").redirectErrorStream(true).start()
        val finished = proc.waitFor(3, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return@runCatching DesktopPowerStatus()
        }
        val out = proc.inputStream.bufferedReader().use { it.readText() }
        parseMacPmset(out)
    }.getOrDefault(DesktopPowerStatus())

    private fun queryLinux(): DesktopPowerStatus = runCatching {
        val psDir = File("/sys/class/power_supply")
        val bat = psDir.listFiles()?.firstOrNull { it.name.startsWith("BAT", ignoreCase = true) }
            ?: return@runCatching DesktopPowerStatus()
        val status = File(bat, "status").takeIf { it.isFile }?.readText()?.trim().orEmpty()
        val cap = File(bat, "capacity").takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull()?.coerceIn(0, 100)
        DesktopPowerStatus(
            onBattery = status.equals("Discharging", ignoreCase = true),
            batteryPercent = cap,
            isDetected = cap != null || status.isNotBlank()
        )
    }.getOrDefault(DesktopPowerStatus())
}
