package com.praveenpuglia.cleansms.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Writes app/src/release/generated/baselineProfiles. Run scripts/baseline-profile.sh, which seeds
 * the emulator's inbox first so the journeys have threads to open.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    /** Cold start to the inbox only: this one also feeds the startup profile (dex layout). */
    @Test
    fun startup() = rule.collect(PACKAGE, includeInStartupProfile = true) {
        openInbox()
    }

    /** What people do most after startup: switch tabs, scroll, read a thread, look at Highlights. */
    @Test
    fun commonJourneys() = rule.collect(PACKAGE) {
        openInbox()
        val width = device.displayWidth
        val height = device.displayHeight
        repeat(3) {
            device.swipe(width * 4 / 5, height / 2, width / 5, height / 2, 20)
            device.waitForIdle()
        }
        device.findObject(By.res("main_tab_0"))?.click()
        device.waitForIdle()
        device.findObject(By.scrollable(true))?.run {
            fling(Direction.DOWN)
            fling(Direction.UP)
        }
        device.findObject(By.res(Pattern.compile("main_thread_\\d+")))?.let { thread ->
            thread.click()
            device.waitForIdle()
            device.findObject(By.scrollable(true))?.fling(Direction.UP)
            device.pressBack()
            device.wait(Until.hasObject(By.res(TABS)), TIMEOUT_MS)
        }
        device.findObject(By.text("Highlights"))?.let {
            it.click()
            device.waitForIdle()
        }
    }

    private fun MacrobenchmarkScope.openInbox() {
        // The inbox shows only once the app is the SMS app and exempt from battery optimisation
        device.executeShellCommand("cmd role add-role-holder android.app.role.SMS $PACKAGE 0")
        device.executeShellCommand("cmd deviceidle whitelist +$PACKAGE")
        listOf("READ_CONTACTS", "POST_NOTIFICATIONS").forEach {
            device.executeShellCommand("pm grant $PACKAGE android.permission.$it")
        }
        pressHome()
        startActivityAndWait()
        device.findObject(By.text("Continue"))?.click() // onboarding, first run only
        check(device.wait(Until.hasObject(By.res(TABS)), TIMEOUT_MS)) { "Inbox did not open" }
        device.findObject(By.text("Got it"))?.click() // tab reorder hint, first run only
    }

    private companion object {
        const val PACKAGE = "com.praveenpuglia.cleansms"
        const val TABS = "main_tabs"
        const val TIMEOUT_MS = 10_000L
    }
}
