package com.praveenpuglia.cleansms.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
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
    device.findObject(By.text("Continue"))?.click() // onboarding, first run only
    check(device.wait(Until.hasObject(By.res(TABS)), TIMEOUT_MS)) { "Inbox did not open" }
    device.findObject(By.text("Got it"))?.click() // tab reorder hint, first run only
}

internal fun MacrobenchmarkScope.openInbox() {
    grantInboxAccess()
    pressHome()
    startActivityAndWait()
    waitForInbox()
}
