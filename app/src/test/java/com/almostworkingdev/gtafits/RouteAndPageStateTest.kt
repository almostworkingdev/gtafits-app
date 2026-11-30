package com.almostworkingdev.gtafits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteAndPageStateTest {
    private fun route(url: String, main: Boolean = true, gesture: Boolean = true, redirect: Boolean = false) =
        Links.route(url, main, gesture, redirect)

    @Test fun adFrameCannotLaunchAppsWithoutTap() {
        assertEquals(Route.BLOCK, route("market://details?id=x", main = false, gesture = false))
        assertEquals(Route.BLOCK, route("intent://x#Intent;end", main = true, gesture = false))
        assertEquals(Route.EXTERNAL, route("market://details?id=x", main = false, gesture = true))
    }

    @Test fun subframeHttpLoadsInItsFrame() {
        assertEquals(Route.ALLOW, route("https://ads.example.com/x", main = false, gesture = false))
        assertEquals(Route.ALLOW, route("https://www.gtafits.com/embed", main = false, gesture = false))
    }

    @Test fun mainFrame() {
        assertEquals(Route.ALLOW, route("https://gtafits.com/outfits"))
        assertEquals(Route.REWRITE, route("https://www.gtafits.com/outfits"))
        assertEquals(Route.EXTERNAL, route("https://go.skimresources.com/?u=x"))
    }

    @Test fun serverRedirectToWwwIsNotFoughtInALoop() {
        assertEquals(Route.ALLOW, route("https://www.gtafits.com/outfits", redirect = true))
    }

    @Test fun failedLoadNeverCountsAsOnSite() {
        val s = PageState()
        s.started(); s.error(mainFrame = true)
        assertFalse(s.finished("https://gtafits.com/outfits"))
        assertFalse(s.onSite("https://gtafits.com/outfits"))

        s.started()
        assertTrue(s.finished("https://gtafits.com/outfits")) // first real load
        assertTrue(s.onSite("https://gtafits.com/outfits"))
        assertFalse(s.onSite("https://cdn.gtafits.com/a.jpg"))

        s.started(); s.error(mainFrame = true); s.finished("https://gtafits.com/stores")
        assertFalse(s.onSite("https://gtafits.com/stores")) // went offline later

        s.started(); s.error(mainFrame = false)
        assertFalse(s.finished("https://gtafits.com/map")) // not the first load any more
        assertTrue(s.onSite("https://gtafits.com/map")) // sub-resource errors don't count
    }
}
