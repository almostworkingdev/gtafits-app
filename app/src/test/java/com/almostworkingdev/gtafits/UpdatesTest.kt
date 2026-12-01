package com.almostworkingdev.gtafits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun versionOf() {
        assertEquals(12, Updates.versionOf("v12"))
        assertNull(Updates.versionOf("1.0"))
        assertNull(Updates.versionOf("v"))
    }

    @Test fun isNewer() {
        assertTrue(Updates.isNewer("v13", 12))
        assertFalse(Updates.isNewer("v12", 12))
        assertFalse(Updates.isNewer("garbage", 12))
    }

    @Test fun parse() {
        assertEquals(Updates.Release("v3", "https://x", null), Updates.parse("""{"tag_name":"v3","html_url":"https://x"}"""))
        assertNull(Updates.parse("nope"))
        assertNull(Updates.parse("""{"message":"Not Found"}"""))
    }

    @Test fun parseFindsApkAsset() {
        val json = """{"tag_name":"v4","html_url":"https://x","assets":[
            {"name":"notes.txt","browser_download_url":"https://d/notes.txt"},
            {"name":"gtafits.apk","browser_download_url":"https://d/gtafits.apk"}]}"""
        assertEquals("https://d/gtafits.apk", Updates.parse(json)?.apkUrl)
    }

    @Test fun downloadedApkNamesAndCleanup() {
        assertEquals("update-v4.apk", Updates.apkName("v4"))
        assertTrue(Updates.isStaleApk("update-v3.apk", 3))
        assertTrue(Updates.isStaleApk("update-v2.apk", 3))
        assertFalse(Updates.isStaleApk("update-v4.apk", 3))
        assertTrue(Updates.isStaleApk("update-junk.apk", 3))
    }
}
