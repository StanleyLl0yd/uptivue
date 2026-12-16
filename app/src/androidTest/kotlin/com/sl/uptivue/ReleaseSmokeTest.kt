package com.sl.uptivue

import android.app.ActivityManager
import android.app.job.JobScheduler
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.database.sqlite.SQLiteDatabase
import android.os.PowerManager
import android.view.accessibility.AccessibilityNodeInfo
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
        for (down in listOf(true, false)) {
            repeat(16) {
                val viewport = device.findObject(By.scrollable(true))?.visibleBounds
                if (viewport != null && viewport.height() > 0 && viewport.width() > 0) {
                    val x = viewport.left + viewport.width() * 4 / 5
                    val upper = viewport.top + viewport.height() / 3
                    val lower = viewport.top + viewport.height() * 3 / 4
                    val from = if (down) lower else upper
                    val to = if (down) upper else lower
                    device.swipe(x, from, x, to, 70)
                    device.waitForIdle(1_000)
                }
                if (device.wait(Until.hasObject(selector), 1_000)) return
            }
        }
        val knownStates =
            listOf(
                "test_idle",
                "working",
                "test_full",
                "storage_unavailable",
                "test_recorded",
                "power_unobserved",
                "power_history_loaded",
                "power_history_failed",
                "power_history_deleted",
                "schedule_unknown",
                "schedule_pending",
                "schedule_unavailable",
                "schedule_observed",
                "schedule_cancelled",
                "notification_idle",
                "notification_access_denied",
                "notification_access_unknown",
            )
        val visibleStates = knownStates.filter { device.hasObject(By.text(label(it))) }
        assertTrue(
            "Missing: $label; visible diagnostic states: $visibleStates; package: ${device.currentPackageName}",
            device.wait(Until.hasObject(selector), 3_000),
        )
    }

    private fun tap(name: String) {
        expect(name)
        device.waitForIdle(2_000)
        val text = label(name)
        val root = requireNotNull(instrumentation.uiAutomation.rootInActiveWindow)
        val click = AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK.id
        val controls =
            visibleLabels(root, text)
                .mapNotNull { node ->
                    generateSequence(node) { it.parent }
                        .takeWhile { it.packageName?.toString() == context.packageName }
                        .firstOrNull { control ->
                            control.isVisibleToUser && control.isEnabled &&
                                control.actionList.any { it.id == click }
                        }
                }.distinct()
        val control =
            requireNotNull(controls.singleOrNull()) {
                "Expected one enabled accessible action for $name; found ${controls.size}"
            }
        assertTrue("Accessible action failed for $name", control.performAction(click))
        device.waitForIdle(1_000)
    }

    private fun visibleLabels(
        root: AccessibilityNodeInfo,
        text: String,
    ): List<AccessibilityNodeInfo> {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        val matches = mutableListOf<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.packageName?.toString() == context.packageName) {
                if (node.isVisibleToUser && node.text?.toString() == text) matches += node
                for (index in 0 until node.childCount) {
                    node.getChild(index)?.let(queue::addLast)
                }
            }
        }
        return matches
    }

    private fun persistedCount(query: String): String =
        runCatching {
            SQLiteDatabase
                .openDatabase(context.getDatabasePath("evidence.db").path, null, SQLiteDatabase.OPEN_READONLY)
                .use { db ->
                    db.rawQuery(query, null).use { cursor ->
                        check(cursor.moveToFirst())
                        cursor.getInt(0).toString()
                    }
                }
        }.getOrDefault("unavailable")

    @Test fun recordAndInspect() {
        tap("diagnostics")
        expect("test_explanation")
        tap("record_test")
        try {
            expect("test_recorded")
        } catch (failure: AssertionError) {
            val count = persistedCount("SELECT COUNT(*) FROM test_evidence")
            throw AssertionError("Synthetic record UI assertion failed; persisted count: $count", failure)
        }
        assertEquals("1", persistedCount("SELECT COUNT(*) FROM test_evidence"))
        tap("history")
        expect("point_coverage")
        tap("timeline_open")
        expect("timeline_scope")
        expectText(quantityLabel("timeline_count", 1))
        expect("timeline_point")
        tap("timeline_network")
        expect("timeline_empty")
        expectText(quantityLabel("timeline_count", 0))
        tap("timeline_all")
        expectText(quantityLabel("timeline_count", 1))
        tap("timeline_close")
        tap("settings")
        tap("dark_theme")
        device.waitForIdle()
        tap("back")
    }

    @Test fun verifyRetainedAndDelete() {
        tap("history")
        expect("point_coverage")
        assertEquals("1", persistedCount("SELECT COUNT(*) FROM test_evidence"))
        tap("delete_tests")
        expect("no_tests")
        assertEquals("0", persistedCount("SELECT COUNT(*) FROM test_evidence"))
        tap("timeline_open")
        expect("timeline_empty")
        expectText(quantityLabel("timeline_count", 0))
        tap("timeline_close")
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
        val countQuery = "SELECT COUNT(*) FROM power_snapshot"
        assertEquals("1", persistedCount(countQuery))
        tap("power_history_load")
        expect("power_history_loaded")
        expectText(quantityLabel("power_history_count", 1))
        tap("power_history_delete")
        tap("network_delete_confirm")
        expect("power_history_deleted")
        expectText(quantityLabel("power_history_count", 0))
        assertEquals("0", persistedCount(countQuery))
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
        expect("notification_source")
        val source = "com.android.shell"
        val field = requireNotNull(device.findObject(By.clazz("android.widget.EditText")))
        field.text = source
        assertTrue(
            "Synthetic source was not entered",
            device.wait(Until.hasObject(By.clazz("android.widget.EditText").text(source)), 5_000),
        )
        expect("notification_start")
        val start = device.findObject(By.text(label("notification_start")))
        val control = generateSequence(start) { it.parent }.firstOrNull { it.isClickable }
        assertTrue("Denied access exposes an enabled start action", control == null || !control.isEnabled)
        start.click()
        expect("notification_idle")
        expect("notification_access_denied")
        expectText(source)
    }

    @Test
    fun cancelScheduledWork() {
        openScheduleProbe()
        expectSchedulePending()
        tap("schedule_cancel")
        expect("schedule_cancelled")
        assertTrue("Cancelled job still pending", scheduler().getPendingJob(87013) == null)
    }

    @Test
    fun inspectScheduledWork() {
        openScheduleProbe()
        expectSchedulePending()
        val observed = By.text(label("schedule_observed"))
        assertTrue("No natural scheduled callback in fixture", device.wait(Until.hasObject(observed), 90_000))
    }

    private fun openScheduleProbe() {
        tap("diagnostics")
        expect("schedule_unknown")
        tap("schedule_start")
    }

    private fun scheduler(): JobScheduler = requireNotNull(context.getSystemService(JobScheduler::class.java))

    private fun expectSchedulePending() {
        val pending = By.text(label("schedule_pending"))
        val visible = device.wait(Until.hasObject(pending), 5_000)
        val jobPresent = scheduler().getPendingJob(87013) != null
        val states =
            listOf("schedule_unknown", "schedule_unavailable", "schedule_cancelled", "schedule_observed")
                .filter { device.hasObject(By.text(label(it))) }
        assertTrue(
            "Pending state not visible; scheduler job present: $jobPresent; visible states: $states",
            visible,
        )
        assertTrue("Accepted job missing from Android scheduler", scheduler().getPendingJob(87013) != null)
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
