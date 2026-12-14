package com.sl.uptivue

import android.app.ActivityManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.PowerManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseSmokeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    @Before fun launch() {
        assertEquals("com.sl.uptivue", context.packageName)
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)
        val intent = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        expect("coverage_unknown")
    }

    private fun label(name: String): String {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        assertTrue("Missing string resource: $name", id != 0)
        return context.getString(id)
    }

    private fun expect(name: String) = expectText(label(name))

    private fun expectText(label: String) {
        val selector = By.text(label)
        if (device.wait(Until.hasObject(selector), 3_000)) return
        val width = device.displayWidth
        val height = device.displayHeight
        for (down in listOf(true, false)) {
            repeat(12) {
                val from = if (down) height * 3 / 5 else height * 2 / 5
                val to = if (down) height * 2 / 5 else height * 3 / 5
                device.swipe(width / 2, from, width / 2, to, 40)
                device.waitForIdle(1_000)
                if (device.wait(Until.hasObject(selector), 1_000)) return
            }
        }
        val knownStates = listOf("test_idle", "working", "test_full", "storage_unavailable", "test_recorded")
        val visibleStates = knownStates.filter { device.hasObject(By.text(label(it))) }
        assertTrue(
            "Missing: $label; visible storage states: $visibleStates",
            device.wait(Until.hasObject(selector), 3_000),
        )
    }

    private fun tap(name: String) {
        expect(name)
        device.findObject(By.text(label(name))).click()
    }

    @Test fun recordAndInspect() {
        tap("diagnostics")
        expect("test_explanation")
        tap("record_test")
        expect("test_recorded")
        tap("history")
        expect("point_coverage")
        tap("settings")
        tap("dark_theme")
        device.waitForIdle()
        tap("back")
    }

    @Test fun verifyRetainedAndDelete() {
        tap("history")
        expect("point_coverage")
        tap("delete_tests")
        expect("no_tests")
        tap("overview")
        expect("coverage_unknown")
    }

    @Test
    fun inspectPowerSnapshot() {
        tap("diagnostics")
        expect("power_unobserved")
        tap("power_read")
        expect("power_snapshot_saved")
        val power = requireNotNull(context.getSystemService(PowerManager::class.java))
        val activity = requireNotNull(context.getSystemService(ActivityManager::class.java))
        expectFlag("power_saver", power.isPowerSaveMode)
        expectFlag("power_idle", power.isDeviceIdleMode)
        expectFlag("power_background_restriction", activity.isBackgroundRestricted)
        expectFlag("power_allowlist", power.isIgnoringBatteryOptimizations(context.packageName))
    }

    @Test
    fun retainedPowerHistoryAndDeletion() {
        tap("diagnostics")
        expect("power_unobserved")
        tap("power_history_load")
        expectText(quantityLabel("power_history_count", 1))
        tap("power_history_delete")
        tap("network_delete_confirm")
        expect("power_history_deleted")
        expectText(quantityLabel("power_history_count", 0))
    }

    private fun quantityLabel(
        name: String,
        count: Int,
    ): String {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        assertTrue(id != 0)
        return context.getString(id, count)
    }

    @Test
    fun notificationAccessDeniedLeavesObservationUnavailable() {
        tap("diagnostics")
        expect("notification_access_denied")
        expect("notification_idle")
        tap("notification_source")
        device.findObject(By.clazz("android.widget.EditText")).text = "com.android.shell"
        device.pressBack()
        expect("notification_start")
        val start = device.findObject(By.text(label("notification_start")))
        val control = generateSequence(start) { it.parent }.firstOrNull { it.isClickable }
        assertTrue("Denied access exposes an enabled start action", control == null || !control.isEnabled)
        start.click()
        expect("notification_idle")
        expect("notification_access_denied")
    }

    private fun expectFlag(
        name: String,
        expected: Boolean,
    ) {
        val id = context.resources.getIdentifier("power_flag_value", "string", context.packageName)
        assertTrue(id != 0)
        expectText(context.getString(id, label(name), label(if (expected) "power_yes" else "power_no")))
    }
}
