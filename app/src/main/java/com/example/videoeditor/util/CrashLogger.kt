package com.example.videoeditor.util

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Saves the stack trace of an uncaught crash to a file so the next launch can show it.
 * Lets a crash be reported from a phone without a computer or adb.
 */
object CrashLogger {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val text = buildString {
                    append("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}\n")
                    append("Thread: ${thread.name}\n\n")
                    append(Log.getStackTraceString(error))
                }.take(12_000)
                File(app.filesDir, FILE).writeText(text)
            } catch (_: Throwable) {
                // never let the logger itself hide the real crash
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? =
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
