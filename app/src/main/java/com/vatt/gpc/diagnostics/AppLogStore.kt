package com.vatt.gpc.diagnostics

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogStore {
    private const val MAX_BYTES = 256 * 1024
    @Volatile private var appContext: Context? = null

    fun init(context: Context) { appContext = context.applicationContext }

    private fun logFile(): File? = appContext?.let { File(it.filesDir, "app.log") }

    @Synchronized fun log(tag: String, message: String, error: Throwable? = null) {
        try {
            val file = logFile() ?: return
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val stack = error?.let { "\n" + it.stackTraceToString() } ?: ""
            file.appendText("$time [$tag] $message$stack\n")
            if (file.length() > MAX_BYTES) {
                val text = file.readText()
                file.writeText(text.takeLast(MAX_BYTES / 2))
            }
        } catch (_: Throwable) { }
    }

    @Synchronized fun read(): String = try { logFile()?.takeIf { it.isFile }?.readText() ?: "" } catch (_: Throwable) { "" }

    @Synchronized fun clear() { try { logFile()?.delete() } catch (_: Throwable) { } }

    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log("CRASH", "Uncaught on ${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }
    }
}
