package com.pkemu.app

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * PKEmu error logging — any error/crash is saved to the Documents folder:
 *   Primary : <Public Documents>/PKEmu/pkemu-errors.log   (visible in Files > Documents)
 *   Fallback: <app external files>/Documents/PKEmu/pkemu-errors.log
 *   Last    : <internal files>/logs/pkemu-errors.log
 * Thread-safe, append-only, flushed immediately (errors are rare, so this
 * costs nothing during gameplay). Also installs an uncaught-exception
 * handler so even crashes that kill the app leave a readable log behind.
 */
object ErrorLog {
    private const val FILE_NAME = "pkemu-errors.log"
    @Volatile private var appCtx: Context? = null
    @Volatile private var initialised = false
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val lock = Any()

    fun init(ctx: Context) {
        if (initialised) return
        initialised = true
        appCtx = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log("CRASH", "Uncaught exception on thread '${thread.name}'", error)
            if (previous != null) previous.uncaughtException(thread, error)
            else throw error
        }
        log("INFO", "PKEmu started - errors will be saved to Documents/PKEmu/$FILE_NAME", null)
    }

    /** All candidate log files, primary (public Documents) first. */
    fun logFiles(ctx: Context = appCtx ?: throw IllegalStateException("ErrorLog not initialised")): List<File> {
        val dirs = mutableListOf<File>()
        try {
            val pub = File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOCUMENTS), "PKEmu")
            dirs += pub
        } catch (_: Throwable) { /* scoped storage on some OEMs */ }
        ctx.getExternalFilesDir(null)?.let { dirs += File(it, "Documents/PKEmu") }
        dirs += File(ctx.filesDir, "logs")
        return dirs.map { File(it, FILE_NAME) }
    }

    fun primaryLogFile(ctx: Context): File = logFiles(ctx).first()

    fun log(tag: String, message: String, error: Throwable? = null) {
        val ctx = appCtx ?: return
        val entry = buildString {
            append(fmt.format(Date()))
            append(" [").append(tag).append("] ").append(message).append('\n')
            append("  device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            append(" | Android ").append(Build.VERSION.RELEASE)
            append(" (API ").append(Build.VERSION.SDK_INT).append(") | abi ")
            append(Build.SUPPORTED_ABIS.firstOrNull() ?: "?").append('\n')
            if (error != null) {
                val sw = StringWriter(); error.printStackTrace(PrintWriter(sw))
                append(sw.toString())
            }
            append("----\n")
        }
        synchronized(lock) {
            for (file in logFiles(ctx)) {
                try {
                    file.parentFile?.mkdirs()
                    file.appendText(entry)
                    return // first writable location wins (Documents usually)
                } catch (_: Throwable) { /* try next fallback */ }
            }
        }
    }

    /** Read the tail of the error log (for the in-app viewer / sharing). */
    fun readTail(ctx: Context, maxLines: Int = 200): String {
        for (file in logFiles(ctx)) {
            try {
                if (file.exists()) {
                    val lines = file.readLines()
                    return lines.takeLast(maxLines).joinToString("\n")
                        .ifBlank { "(error log is empty)" }
                }
            } catch (_: Throwable) { /* try next */ }
        }
        return "(no error log yet - it will appear at Documents/PKEmu/$FILE_NAME)"
    }

    fun clear(ctx: Context) {
        synchronized(lock) {
            logFiles(ctx).forEach { try { if (it.exists()) it.writeText("") } catch (_: Throwable) {} }
        }
        log("INFO", "Error log cleared by user", null)
    }

    /** Run [block], saving any exception to Documents instead of crashing. */
    inline fun <T> guard(tag: String, block: () -> T): T? = try {
        block()
    } catch (e: Throwable) {
        log(tag, "Recovered from error", e); null
    }
}
