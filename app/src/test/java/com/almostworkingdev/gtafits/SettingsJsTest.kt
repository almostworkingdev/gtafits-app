package com.almostworkingdev.gtafits

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsJsTest {
    @Test fun parseReadDecodesEvaluateJavascriptResult() {
        // evaluateJavascript hands back the JSON-encoded string of JSON.stringify([settings, found]).
        val result = "\"[\\\"{\\\\\\\"edition\\\\\\\":\\\\\\\"ultimate\\\\\\\"}\\\",null]\""
        val (settings, found) = SettingsJs.parseRead(result)
        assertEquals("ultimate", settings.getString("edition"))
        assertEquals(0, found.length())
    }

    @Test fun parseReadToleratesGarbage() {
        for (bad in listOf(null, "garbage", "null", "\"[\\\"not json\\\",\\\"{}\\\"]\"")) {
            val (s, f) = SettingsJs.parseRead(bad)
            assertEquals(0, s.length())
            assertEquals(0, f.length())
        }
    }

    @Test fun writeQuotesSafely() {
        assertEquals(
            "localStorage.setItem(\"gfp:found\",\"{\\\"1\\\":true}\")",
            SettingsJs.write("gfp:found", "{\"1\":true}"),
        )
    }

    @Test fun knownStoresMatchSpec() {
        assertEquals(13, KnownStores.all.size)
        assertEquals(KnownStores.Store("638874329", "Stock 305", "Ultimate only"), KnownStores.all.first())
        assertEquals(KnownStores.Store("546385998", "Dr Froogal", "Opens in Vice-Dale County"), KnownStores.all.last())
    }
}
