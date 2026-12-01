package com.almostworkingdev.gtafits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FixScriptTest {
    @get:Rule val tmp = TemporaryFolder()
    private val good = "(function(){ history.pushState })()"

    @Test fun valid() {
        assertTrue(FixScript.isValid(good))
        assertFalse(FixScript.isValid(""))
        assertFalse(FixScript.isValid(null))
        assertFalse(FixScript.isValid("<html>404</html>"))
        assertFalse(FixScript.isValid("history.pushState" + " ".repeat(1_048_576)))
    }

    @Test fun saveKeepsOldCopyWhenNewOneIsBad() {
        val f = File(tmp.root, "fixes.js")
        assertTrue(FixScript.save(good, f))
        assertEquals(good, f.readText())
        assertFalse(FixScript.save("<html>error</html>", f))
        assertEquals(good, f.readText())
        assertFalse(File(tmp.root, "fixes.js.tmp").exists())
    }

    @Test fun saveLeavesIdenticalCopyUntouched() {
        val f = File(tmp.root, "fixes.js")
        assertTrue(FixScript.save(good, f))
        f.setLastModified(1_000_000_000_000)
        assertTrue(FixScript.save(good, f))
        assertEquals(1_000_000_000_000, f.lastModified())
    }

    @Test fun pickFallsBackToBundled() {
        val f = File(tmp.root, "fixes.js")
        assertEquals("bundled", FixScript.pick(f) { "bundled" })
        f.writeText("junk")
        assertEquals("bundled", FixScript.pick(f) { "bundled" })
        f.writeText(good)
        assertEquals(good, FixScript.pick(f) { "bundled" })
    }

    @Test fun fetchReturnsNullWhenUnreachable() {
        assertEquals(null, FixScript.fetch("http://127.0.0.1:9/nothing", 500))
    }
}
