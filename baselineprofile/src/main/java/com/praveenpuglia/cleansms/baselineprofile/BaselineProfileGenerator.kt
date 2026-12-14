package com.praveenpuglia.cleansms.baselineprofile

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
        onObject(By.res("main_tab_0")) { it.click() }
        device.waitForIdle()
        onObject(By.scrollable(true)) { it.fling(Direction.DOWN) }
        onObject(By.scrollable(true)) { it.fling(Direction.UP) }
        if (onObject(By.res(Pattern.compile("main_thread_\\d+"))) { it.click() }) {
            device.waitForIdle()
            onObject(By.scrollable(true)) { it.fling(Direction.UP) }
            device.pressBack()
            device.wait(Until.hasObject(By.res(TABS)), TIMEOUT_MS)
        }
        if (onObject(By.text("Highlights")) { it.click() }) device.waitForIdle()
    }
}
