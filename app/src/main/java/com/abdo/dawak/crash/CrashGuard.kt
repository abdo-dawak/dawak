package com.abdo.dawak.crash

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import com.abdo.dawak.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The safety net.
 *
 * When something throws and nothing catches it, the process is going to die: no app can stop
 * that. What this does is keep the app from vanishing silently. It writes what happened to a file
 * and opens [CrashActivity] - which runs in its own process, so it outlives the one that died -
 * to say so in plain Arabic, offer a way back to the start, and carry the details he can send.
 *
 * It never swallows the error: after the screen is up, the throwable goes to the platform's own
 * handler, so the system log and the Play Console record the crash exactly as they would without
 * this class.
 */
class CrashGuard(
    private val app: Application,
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            File(app.filesDir, FILE_NAME).writeText(report(app, thread, error))
        } catch (_: Throwable) {
            // failing to record a crash must not throw from inside the crash: carry on below
        }
        try {
            app.startActivity(
                Intent(app, CrashActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                ),
            )
            // the screen lives in another process: give the system a moment to start it before
            // this one is taken down
            Thread.sleep(600)
        } catch (_: Throwable) {
        }
        if (previous != null) {
            previous.uncaughtException(thread, error)
        } else {
            android.os.Process.killProcess(android.os.Process.myPid())
            kotlin.system.exitProcess(10)
        }
    }

    companion object {
        const val FILE_NAME = "last_crash.txt"

        fun file(context: Context): File = File(context.filesDir, FILE_NAME)

        /** The last crash, or null when there has not been one. */
        fun read(context: Context): String? =
            try {
                file(context).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }

        fun clear(context: Context) {
            try {
                file(context).delete()
            } catch (_: Throwable) {
            }
        }

        private fun report(context: Context, thread: Thread, error: Throwable): String {
            val trace = StringWriter()
            PrintWriter(trace).use { error.printStackTrace(it) }
            val when_ = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            return buildString {
                // Latin labels on purpose: the whole block is read left to right, and Arabic
                // labels around Latin values would reorder themselves line by line
                appendLine("Dawak crash report")
                appendLine("When: $when_")
                appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Thread: ${thread.name}")
                appendLine()
                appendLine("$trace")
            }
        }
    }
}
