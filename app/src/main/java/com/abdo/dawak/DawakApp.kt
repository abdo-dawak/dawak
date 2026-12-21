package com.abdo.dawak

import android.app.Application
import android.os.Build
import com.abdo.dawak.crash.CrashGuard
import com.abdo.dawak.data.DawakRepository
import java.io.File

class DawakApp : Application() {

    /**
     * Built on first use rather than at startup, so the crash screen's own process - which is a
     * separate one - never opens the index or Room on the way in.
     */
    val repo: DawakRepository by lazy { DawakRepository(this) }

    override fun onCreate() {
        super.onCreate()
        // the crash screen runs in its own process and needs none of this
        if (isCrashProcess()) return
        Thread.setDefaultUncaughtExceptionHandler(
            CrashGuard(this, Thread.getDefaultUncaughtExceptionHandler()),
        )
    }

    private fun isCrashProcess(): Boolean {
        val name = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Application.getProcessName()
            } else {
                File("/proc/self/cmdline").readText().trim('\u0000', ' ')
            }
        } catch (_: Throwable) {
            ""
        }
        return name.endsWith(":crash")
    }
}
