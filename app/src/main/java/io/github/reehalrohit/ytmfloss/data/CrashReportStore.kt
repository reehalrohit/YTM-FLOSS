package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CrashReport(
    val id: String,
    val fileName: String,
    val timestampIso: String,
    val summary: String,
    val content: String,
    val sizeBytes: Long
)

/**
 * Privacy-first, strictly on-device crash report storage.
 * Captures uncaught exceptions into app-private filesDir/crash_reports so users can inspect,
 * copy, or voluntarily share them via the system share sheet or GitHub Issues.
 * Nothing is ever uploaded automatically.
 */
object CrashReportStore {

    private const val DIR_NAME = "crash_reports"
    private const val MAX_REPORTS = 15
    private const val MAX_CONTENT_CHARS = 24_000
    private const val GITHUB_ISSUES_NEW_URL = "https://github.com/reehalrohit/YTM-FLOSS/issues/new"
    private const val MAX_GITHUB_BODY_CHARS = 3_000

    private val REDACT_REGEX = Regex(
        "(?i)(cookie|authorization|sapisidhash|sapisid|__secure-[a-z0-9]+)\\s*[:=]\\s*[^\\s;&\"']+"
    )
    private val URL_TOKEN_REGEX = Regex("(?i)([?&](?:key|token|sig|signature|s|lsig|po_token)=)[^&\\s]+")

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    saveCrash(appContext, thread.name, throwable)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun saveCrash(context: Context, threadName: String, throwable: Throwable) {
        val dir = reportsDir(context)
        val nowMs = System.currentTimeMillis()
        val version = readAppVersion(context)
        val content = formatCrashReport(
            timestampMs = nowMs,
            appVersionName = version.first,
            appVersionCode = version.second,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER ?: "unknown",
            model = Build.MODEL ?: "unknown",
            abis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty().ifBlank { "unknown" },
            threadName = threadName,
            exceptionClass = throwable.javaClass.name,
            exceptionMessage = throwable.message,
            stackTrace = stackTraceToString(throwable)
        )
        val fileName = "crash_$nowMs.txt"
        runCatching {
            File(dir, fileName).writeText(content, Charsets.UTF_8)
            pruneDirectory(dir, MAX_REPORTS)
        }
    }

    fun listReports(context: Context): List<CrashReport> {
        val dir = reportsDir(context)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name }
            .orEmpty()
        return files.mapNotNull { file ->
            runCatching {
                val raw = file.readText(Charsets.UTF_8)
                val parsed = parseSummary(raw, file.name)
                CrashReport(
                    id = file.nameWithoutExtension,
                    fileName = file.name,
                    timestampIso = parsed.timestampIso,
                    summary = parsed.summary,
                    content = raw,
                    sizeBytes = file.length()
                )
            }.getOrNull()
        }
    }

    fun getReportCount(context: Context): Int {
        val dir = reportsDir(context)
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.size ?: 0
    }

    fun deleteReport(context: Context, fileName: String): Boolean {
        val safeName = File(fileName).name
        if (!safeName.endsWith(".txt")) return false
        return runCatching { File(reportsDir(context), safeName).delete() }.getOrDefault(false)
    }

    fun clearAll(context: Context) {
        val dir = reportsDir(context)
        dir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.forEach {
            runCatching { it.delete() }
        }
    }

    fun buildDeviceDiagnostics(context: Context): String {
        val version = readAppVersion(context)
        val timestamp = formatIsoUtc(System.currentTimeMillis())
        return buildString {
            appendLine("YTM Floss Diagnostic Report")
            appendLine("Timestamp: $timestamp")
            appendLine("App Version: ${version.first} (${version.second})")
            appendLine("Android: ${Build.VERSION.RELEASE ?: "unknown"} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER ?: "unknown"} ${Build.MODEL ?: "unknown"}")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty().ifBlank { "unknown" }}")
            appendLine("Saved Crash Reports: ${getReportCount(context)}")
            appendLine()
            appendLine("Issue Description:")
            appendLine("<Describe what happened here>")
        }.trim()
    }

    internal data class ParsedReportMeta(
        val timestampIso: String,
        val summary: String
    )

    internal fun formatCrashReport(
        timestampMs: Long,
        appVersionName: String,
        appVersionCode: Long,
        androidRelease: String,
        sdkInt: Int,
        manufacturer: String,
        model: String,
        abis: String,
        threadName: String,
        exceptionClass: String,
        exceptionMessage: String?,
        stackTrace: String
    ): String {
        val timestampIso = formatIsoUtc(timestampMs)
        val safeMsg = sanitizeText(exceptionMessage.orEmpty().trim())
        val summaryLine = if (safeMsg.isNotBlank()) "$exceptionClass: $safeMsg" else exceptionClass
        val safeStack = sanitizeText(stackTrace).take(MAX_CONTENT_CHARS - 600)
        return buildString {
            appendLine("YTM Floss Crash Report")
            appendLine("Timestamp: $timestampIso")
            appendLine("App Version: $appVersionName ($appVersionCode)")
            appendLine("Android: $androidRelease (API $sdkInt)")
            appendLine("Device: $manufacturer $model")
            appendLine("ABIs: $abis")
            appendLine("Thread: $threadName")
            appendLine("Exception: $summaryLine")
            appendLine()
            appendLine("Stack Trace:")
            append(safeStack)
            if (stackTrace.length > safeStack.length) {
                append("\n... (truncated)")
            }
        }.take(MAX_CONTENT_CHARS)
    }

    internal fun parseSummary(raw: String, fallbackName: String): ParsedReportMeta {
        var timestamp = ""
        var summary = ""
        for (line in raw.lineSequence()) {
            when {
                timestamp.isEmpty() && line.startsWith("Timestamp:") ->
                    timestamp = line.removePrefix("Timestamp:").trim()
                summary.isEmpty() && line.startsWith("Exception:") ->
                    summary = line.removePrefix("Exception:").trim()
            }
            if (timestamp.isNotEmpty() && summary.isNotEmpty()) break
        }
        return ParsedReportMeta(
            timestampIso = timestamp.ifBlank { fallbackName },
            summary = summary.ifBlank { "Unexpected crash" }
        )
    }

    internal fun sanitizeText(input: String): String {
        return input
            .replace(REDACT_REGEX) { match -> "${match.groupValues[1]}=[REDACTED]" }
            .replace(URL_TOKEN_REGEX) { match -> "${match.groupValues[1]}[REDACTED]" }
    }

    internal fun buildGitHubIssueUrl(reportText: String, titleHint: String): String {
        val title = "Crash: ${titleHint.take(80)}"
        val truncatedBody = if (reportText.length > MAX_GITHUB_BODY_CHARS) {
            reportText.take(MAX_GITHUB_BODY_CHARS) + "\n... (truncated; attach full report if needed)"
        } else {
            reportText
        }
        val body = "### Crash / Issue Report\n```\n$truncatedBody\n```\n\n### Steps to reproduce\n1. "
        val encTitle = URLEncoder.encode(title, "UTF-8")
        val encBody = URLEncoder.encode(body, "UTF-8")
        return "$GITHUB_ISSUES_NEW_URL?title=$encTitle&body=$encBody"
    }

    internal fun selectFilesToPrune(fileNamesNewestFirst: List<String>, maxCount: Int): List<String> {
        if (fileNamesNewestFirst.size <= maxCount) return emptyList()
        return fileNamesNewestFirst.drop(maxCount)
    }

    private fun pruneDirectory(dir: File, maxCount: Int) {
        val names = dir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.map { it.name }
            ?.sortedDescending()
            .orEmpty()
        selectFilesToPrune(names, maxCount).forEach { name ->
            runCatching { File(dir, name).delete() }
        }
    }

    private fun reportsDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    private fun stackTraceToString(throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }

    private fun formatIsoUtc(timeMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timeMs))
    }

    private fun readAppVersion(context: Context): Pair<String, Long> {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            (info.versionName ?: "1.0.0") to PackageInfoCompat.getLongVersionCode(info)
        }.getOrDefault("1.0.0" to 1L)
    }
}
