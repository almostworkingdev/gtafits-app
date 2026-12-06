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

    @Test fun releaseFromRedirect() {
        assertEquals(
            Updates.Release(
                "v4",
                "https://github.com/almostworkingdev/gtafits-app/releases/tag/v4",
                "https://github.com/almostworkingdev/gtafits-app/releases/download/v4/gtafits.apk",
            ),
            Updates.fromLocation("https://github.com/almostworkingdev/gtafits-app/releases/tag/v4"),
        )
        assertNull(Updates.fromLocation(null))
        assertNull(Updates.fromLocation("https://github.com/almostworkingdev/gtafits-app/releases"))
        assertNull(Updates.fromLocation("https://github.com/login?return_to=x"))
    }

    @Test fun downloadedApkNamesAndCleanup() {
        assertEquals("update-v4.apk", Updates.apkName("v4"))
        assertTrue(Updates.isStaleApk("update-v3.apk", 3))
        assertTrue(Updates.isStaleApk("update-v2.apk", 3))
        assertFalse(Updates.isStaleApk("update-v4.apk", 3))
        assertTrue(Updates.isStaleApk("update-junk.apk", 3))
    }
}
