package com.example.utils

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLog {
    const val CRASH_LOG_FILE_NAME = "last_crash.txt"
    const val MAX_CRASH_LOG_BYTES = 100 * 1024
    const val MAX_CRASH_LOG_AGE_MS = 7L * 24L * 60L * 60L * 1000L
    private const val DATE_PATTERN = "yyyy-MM-dd HH:mm:ss"
    private const val ENTRY_PREFIX = "=== "
    private const val DATE_LINE_PREFIX = "Data/Hora: "

    @Volatile
    private var appContext: Context? = null

    private val fileLock = Any()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getCrashLogFile(context: Context): File = File(context.applicationContext.filesDir, CRASH_LOG_FILE_NAME)

    fun record(throwable: Throwable, origem: String, context: Context? = null) {
        try {
            val ctx = context?.applicationContext ?: appContext
            if (ctx == null) {
                Log.w("CrashLog", "Context not initialized for CrashLog.record in $origem", throwable)
                return
            }
            val nowMillis = System.currentTimeMillis()
            val timestamp = formatTimestamp(nowMillis)
            val logEntry = buildString {
                append("=== SWALLOWED EXCEPTION ===\n")
                append(DATE_LINE_PREFIX).append(timestamp).append("\n")
                append("Origem: ").append(origem).append("\n")
                append("Thread: ").append(Thread.currentThread().name).append("\n")
                append("Modelo: ").append(Build.MODEL).append("\n")
                append("SDK: ").append(Build.VERSION.SDK_INT).append("\n")
                append("StackTrace:\n").append(Log.getStackTraceString(throwable)).append("\n")
                append("===========================\n\n")
            }
            synchronized(fileLock) {
                val crashFile = File(ctx.filesDir, CRASH_LOG_FILE_NAME)
                crashFile.appendText(logEntry, Charsets.UTF_8)
                maintainCrashLog(crashFile, nowMillis = nowMillis)
            }
        } catch (e: Exception) {
            Log.w("CrashLog", "Failed to write crash log for $origem", e)
        }
    }

    fun recordUncaught(thread: Thread, throwable: Throwable, context: Context) {
        try {
            val nowMillis = System.currentTimeMillis()
            val timestamp = formatTimestamp(nowMillis)
            val crashReport = buildString {
                append("=== UNCAUGHT CRASH ===\n")
                append(DATE_LINE_PREFIX).append(timestamp).append("\n")
                append("Thread: ").append(thread.name).append("\n")
                append("Modelo: ").append(Build.MODEL).append("\n")
                append("SDK: ").append(Build.VERSION.SDK_INT).append("\n")
                append("StackTrace:\n").append(Log.getStackTraceString(throwable)).append("\n")
                append("=====================\n\n")
            }
            synchronized(fileLock) {
                val crashFile = File(context.applicationContext.filesDir, CRASH_LOG_FILE_NAME)
                crashFile.appendText(crashReport, Charsets.UTF_8)
                maintainCrashLog(crashFile, nowMillis = nowMillis)
            }
        } catch (e: Exception) {
            Log.w("CrashLog", "Failed to write uncaught crash log", e)
        }
    }

    fun maintainCrashLog(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        maxBytes: Int = MAX_CRASH_LOG_BYTES,
        maxAgeMs: Long = MAX_CRASH_LOG_AGE_MS
    ) {
        synchronized(fileLock) {
            val crashFile = File(context.applicationContext.filesDir, CRASH_LOG_FILE_NAME)
            maintainCrashLog(crashFile, nowMillis = nowMillis, maxBytes = maxBytes, maxAgeMs = maxAgeMs)
        }
    }

    /**
     * Preserva o historico de crashes para diagnostico, descartando entradas mais antigas
     * que [maxAgeMs] (padrao 7 dias) e limitando o arquivo a [maxBytes] (padrao ~100 KB).
     */
    fun maintainCrashLog(
        crashFile: File,
        nowMillis: Long = System.currentTimeMillis(),
        maxBytes: Int = MAX_CRASH_LOG_BYTES,
        maxAgeMs: Long = MAX_CRASH_LOG_AGE_MS
    ) {
        runCatching {
            if (!crashFile.exists()) return
            val raw = crashFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) {
                crashFile.delete()
                return
            }

            val cutoffMillis = nowMillis - maxAgeMs
            val entries = splitEntries(raw)

            val filtered = if (entries.isNotEmpty()) {
                entries.filter { entry ->
                    val entryTime = extractEntryTimestampMillis(entry)
                    if (entryTime != null) {
                        entryTime >= cutoffMillis
                    } else {
                        // Se nao ha timestamp parseavel, usa lastModified do arquivo como referencia segura
                        crashFile.lastModified() <= 0L || crashFile.lastModified() >= cutoffMillis
                    }
                }
            } else {
                if (crashFile.lastModified() > 0L && crashFile.lastModified() < cutoffMillis) {
                    emptyList()
                } else {
                    listOf(raw)
                }
            }

            if (filtered.isEmpty()) {
                crashFile.delete()
                return
            }

            // Descarta entradas mais antigas primeiro ate caber em maxBytes
            val kept = ArrayDeque(filtered)
            var combined = kept.joinToString(separator = "")
            while (kept.size > 1 && combined.toByteArray(Charsets.UTF_8).size > maxBytes) {
                kept.removeFirst()
                combined = kept.joinToString(separator = "")
            }

            val finalBytes = combined.toByteArray(Charsets.UTF_8)
            val finalContent = if (finalBytes.size > maxBytes && maxBytes > 0) {
                // Caso uma unica entrada exceda maxBytes, mantem os bytes mais recentes com decodificacao segura
                val startOffset = (finalBytes.size - maxBytes).coerceAtLeast(0)
                String(finalBytes, startOffset, finalBytes.size - startOffset, Charsets.UTF_8)
            } else {
                combined
            }

            if (finalContent != raw) {
                crashFile.writeText(finalContent, Charsets.UTF_8)
            }
        }.onFailure { e ->
            Log.w("CrashLog", "Failed to maintain crash log", e)
        }
    }

    private fun splitEntries(raw: String): List<String> {
        val starts = mutableListOf<Int>()
        var idx = 0
        while (idx < raw.length) {
            val isStartOfLine = idx == 0 || raw[idx - 1] == '\n'
            if (isStartOfLine && raw.startsWith(ENTRY_PREFIX, idx)) {
                starts.add(idx)
            }
            val nextNl = raw.indexOf('\n', idx)
            if (nextNl == -1) break
            idx = nextNl + 1
        }
        if (starts.isEmpty()) return emptyList()
        val result = ArrayList<String>(starts.size)
        for (i in starts.indices) {
            val start = starts[i]
            val end = if (i + 1 < starts.size) starts[i + 1] else raw.length
            val chunk = raw.substring(start, end)
            if (chunk.isNotBlank()) result.add(chunk)
        }
        return result
    }

    private fun extractEntryTimestampMillis(entry: String): Long? {
        val lineStart = entry.indexOf(DATE_LINE_PREFIX)
        if (lineStart < 0) return null
        val valueStart = lineStart + DATE_LINE_PREFIX.length
        val lineEnd = entry.indexOf('\n', valueStart).let { if (it < 0) entry.length else it }
        val rawTs = entry.substring(valueStart, lineEnd).trim()
        if (rawTs.isBlank()) return null
        return runCatching {
            SimpleDateFormat(DATE_PATTERN, Locale.US).apply { isLenient = false }.parse(rawTs)?.time
        }.getOrNull()
    }

    private fun formatTimestamp(nowMillis: Long): String {
        return SimpleDateFormat(DATE_PATTERN, Locale.US).format(Date(nowMillis))
    }
}
