package com.sl.uptivue

import android.content.Intent
import android.content.pm.ApplicationInfo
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

    private fun expect(name: String) {
        val label = label(name)
        val selector = By.text(label)
        if (device.wait(Until.hasObject(selector), 3_000)) return
        val width = device.displayWidth
        val height = device.displayHeight
        for (down in listOf(true, false)) {
            repeat(7) {
                val from = if (down) height * 3 / 4 else height / 3
                val to = if (down) height / 3 else height * 3 / 4
                device.swipe(width / 2, from, width / 2, to, 25)
                if (device.wait(Until.hasObject(selector), 1_000)) return
            }
        }
        assertTrue("Missing: $label", device.wait(Until.hasObject(selector), 3_000))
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
}
