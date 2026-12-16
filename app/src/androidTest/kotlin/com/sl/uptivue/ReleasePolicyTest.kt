package com.sl.uptivue

import android.content.pm.ApplicationInfo
import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
class ReleasePolicyTest {
    @Test
    fun installedReleaseRejectsBackupAndCleartext() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val flags = context.applicationInfo.flags
        assertEquals(0, flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        assertEquals(0, flags and ApplicationInfo.FLAG_DEBUGGABLE)
        assertEquals(0, flags and ApplicationInfo.FLAG_TEST_ONLY)
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
        val resource = context.resources.getIdentifier("data_extraction_rules", "xml", context.packageName)
        assertTrue("Packaged extraction rules required", resource != 0)
        val expected =
            setOf(
                "root",
                "file",
                "database",
                "sharedpref",
                "external",
                "device_root",
                "device_file",
                "device_database",
                "device_sharedpref",
            )
        val sections = context.resources.getXml(resource).use(::readExclusions)
        assertEquals(setOf("cloud-backup", "device-transfer"), sections.keys)
        assertEquals(expected, sections["cloud-backup"])
        assertEquals(expected, sections["device-transfer"])
    }

    private fun readExclusions(parser: XmlPullParser): Map<String, Set<String>> {
        val sections = mutableMapOf<String, MutableSet<String>>()
        var section: String? = null
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> section = startTag(parser, section, sections)
                XmlPullParser.END_TAG -> if (parser.name == section) section = null
            }
            parser.next()
        }
        return sections
    }

    private fun startTag(
        parser: XmlPullParser,
        section: String?,
        sections: MutableMap<String, MutableSet<String>>,
    ): String? =
        when (parser.name) {
            "data-extraction-rules" -> {
                section
            }

            "cloud-backup", "device-transfer" -> {
                assertTrue(
                    "Unexpected nested or duplicate extraction section",
                    section == null && parser.name !in sections,
                )
                sections[parser.name] = mutableSetOf()
                parser.name
            }

            "exclude" -> {
                assertEquals(".", parser.getAttributeValue(null, "path"))
                val domain = requireNotNull(parser.getAttributeValue(null, "domain"))
                assertTrue(sections.getValue(requireNotNull(section)).add(domain))
                section
            }

            else -> {
                error("Unexpected extraction rule")
            }
        }
}
