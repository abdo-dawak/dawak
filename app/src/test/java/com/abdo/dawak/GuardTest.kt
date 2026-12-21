package com.abdo.dawak

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.abdo.dawak.crash.CrashGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The safety net is installed by the app itself, not by a screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GuardTest {

    @Test
    fun theAppInstallsTheCrashGuard() {
        ApplicationProvider.getApplicationContext<Context>()
        assertTrue(
            "the default handler is the app's guard",
            Thread.getDefaultUncaughtExceptionHandler() is CrashGuard,
        )
    }
}
