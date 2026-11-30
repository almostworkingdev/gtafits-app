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
        assertEquals(Updates.Release("v3", "https://x"), Updates.parse("""{"tag_name":"v3","html_url":"https://x"}"""))
        assertNull(Updates.parse("nope"))
        assertNull(Updates.parse("""{"message":"Not Found"}"""))
    }
}
