package com.praveenpuglia.cleansms.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

internal const val PACKAGE = "com.praveenpuglia.cleansms"
internal const val TABS = "main_tabs"
internal const val TIMEOUT_MS = 10_000L

/** The inbox shows only once the app is the SMS app and exempt from battery optimisation. */
internal fun MacrobenchmarkScope.grantInboxAccess() {
    device.executeShellCommand("cmd role add-role-holder android.app.role.SMS $PACKAGE 0")
    device.executeShellCommand("cmd deviceidle whitelist +$PACKAGE")
    listOf("READ_CONTACTS", "POST_NOTIFICATIONS").forEach {
        device.executeShellCommand("pm grant $PACKAGE android.permission.$it")
    }
}

/** Waits for the inbox, getting past first-run onboarding and the tab hint. */
internal fun MacrobenchmarkScope.waitForInbox() {
    onObject(By.text("Continue")) { it.click() } // onboarding, first run only
    check(device.wait(Until.hasObject(By.res(TABS)), TIMEOUT_MS)) { "Inbox did not open" }
    onObject(By.text("Got it")) { it.click() } // tab reorder hint, first run only
}

/**
 * Runs [action] on the element [selector] finds, if it's on screen. A recomposition can replace the
 * element between finding and acting on it (slow CI emulators), so it finds it again and retries.
 */
internal fun MacrobenchmarkScope.onObject(selector: BySelector, action: (UiObject2) -> Unit): Boolean {
    repeat(3) {
        val target = device.findObject(selector) ?: return false
        try {
            action(target)
            return true
        } catch (_: StaleObjectException) {
            device.waitForIdle()
        }
    }
    return false
}

internal fun MacrobenchmarkScope.openInbox() {
    grantInboxAccess()
    pressHome()
    startActivityAndWait()
    waitForInbox()
}
