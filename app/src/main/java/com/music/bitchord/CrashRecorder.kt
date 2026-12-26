package com.music.bitchord

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% offline local crash recorder and recovery reader.
 *
 * Captures uncaught JVM/Kotlin exceptions to app-private storage (`last_crash.txt`)
 * and, on Android 11+, also inspects [ActivityManager.getHistoricalProcessExitReasons]
 * so native or OS-level crashes still surface an actionable report on the next launch.
 */
object CrashRecorder {

    private const val CRASH_FILE = "last_crash.txt"
    private const val PREFS_NAME = "bitchord_crash_recorder"
    private const val KEY_LAST_SEEN_EXIT_TS = "last_seen_exit_ts"
    private const val MAX_TRACE_CHARS = 8_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val app = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                writeCrashReport(app, thread.name, throwable)
                previous?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun recordNonFatal(context: Context, where: String, throwable: Throwable) {
        runCatching {
            val file = File(context.applicationContext.filesDir, CRASH_FILE)
            if (!file.exists()) {
                writeCrashReport(context.applicationContext, "non-fatal:$where", throwable)
            }
        }
    }

    fun readPendingCrash(context: Context): String? {
        val app = context.applicationContext
        val file = File(app.filesDir, CRASH_FILE)
        val fileText = runCatching {
            if (file.exists()) file.readText().trim() else null
        }.getOrNull()
        if (!fileText.isNullOrBlank()) return fileText

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return readLatestExitInfo(app)
        }
        return null
    }

    fun clearPendingCrash(context: Context) {
        val app = context.applicationContext
        runCatching { File(app.filesDir, CRASH_FILE).delete() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val manager = app.getSystemService(ActivityManager::class.java) ?: return@runCatching
                val latestTs = manager.getHistoricalProcessExitReasons(app.packageName, 0, 5)
                    .maxOfOrNull { it.timestamp } ?: return@runCatching
                app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_LAST_SEEN_EXIT_TS, latestTs)
                    .apply()
            }
        }
    }

    private fun writeCrashReport(context: Context, threadName: String, throwable: Throwable) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
            val report = buildString {
                appendLine("BitChord Local Crash Report")
                appendLine("Time: $timestamp")
                appendLine("App: ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
                appendLine("Thread: $threadName")
                appendLine()
                appendLine(throwable.stackTraceToString().take(MAX_TRACE_CHARS))
            }
            File(context.filesDir, CRASH_FILE).writeText(report)
        }
    }

    private fun readLatestExitInfo(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val manager = context.getSystemService(ActivityManager::class.java) ?: return null
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastSeen = prefs.getLong(KEY_LAST_SEEN_EXIT_TS, 0L)
            val exits = manager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
            val crash = exits.firstOrNull { info ->
                info.timestamp > lastSeen &&
                    isUnexpectedCrashReason(info.reason, info.status, info.description)
            } ?: return null

            val trace = runCatching {
                crash.traceInputStream?.bufferedReader()?.use { reader ->
                    reader.readText().take(MAX_TRACE_CHARS)
                }
            }.getOrNull()

            buildString {
                appendLine("BitChord Local Exit Report")
                appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(crash.timestamp))}")
                appendLine("App: ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
                appendLine("Process: ${crash.processName}")
                appendLine("Reason: ${reasonName(crash.reason)} (${crash.reason}), status=${crash.status}")
                if (!crash.description.isNullOrBlank()) {
                    appendLine("Description: ${crash.description}")
                }
                if (!trace.isNullOrBlank()) {
                    appendLine()
                    appendLine(trace)
                }
            }.trim()
        }.getOrNull()
    }

    internal fun isUnexpectedCrashReason(reason: Int): Boolean =
        isUnexpectedCrashReason(reason = reason, status = 0, description = null)

    internal fun isUnexpectedCrashReason(
        reason: Int,
        status: Int,
        description: String?,
    ): Boolean {
        if (isNormalExitDescription(description)) return false
        return when (reason) {
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
            ApplicationExitInfo.REASON_SIGNALED,
            -> true
            // REASON_OTHER (13) is used by Xiaomi/HyperOS and other OEMs for
            // Recents swipe-away kills (e.g. "SwipeUpClean", status=0).
            ApplicationExitInfo.REASON_OTHER -> false
            else -> false
        }
    }

    internal fun isNormalExitDescription(description: String?): Boolean {
        val text = description?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (text.isEmpty()) return false
        return NON_CRASH_DESCRIPTION_MARKERS.any { marker -> marker in text }
    }

    private val NON_CRASH_DESCRIPTION_MARKERS = listOf(
        "swipeupclean",
        "onekeyclean",
        "remove task",
        "removetask",
        "clear task",
        "user request",
        "stop task",
        "swipe",
        "from recents",
    )

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> "REASON_$reason"
    }
}
