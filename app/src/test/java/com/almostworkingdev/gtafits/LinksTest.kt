package com.almostworkingdev.gtafits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {
    @Test fun inApp() {
        assertTrue(Links.isInApp("https://gtafits.com/outfits"))
        assertTrue(Links.isInApp("https://www.gtafits.com/x"))
        assertTrue(Links.isInApp("https://cdn.gtafits.com/a.jpg"))
        assertFalse(Links.isInApp("https://go.skimresources.com/?u=x"))
        assertFalse(Links.isInApp("https://evilgtafits.com/"))
        assertFalse(Links.isInApp("mailto:a@b.c"))
        assertFalse(Links.isInApp("not a url"))
    }

    @Test fun canonical() {
        assertEquals("https://gtafits.com/stores/1?a=b#c", Links.canonical("https://www.gtafits.com/stores/1?a=b#c"))
        assertEquals("https://gtafits.com/x", Links.canonical("http://gtafits.com/x"))
        assertEquals("https://example.com/", Links.canonical("https://example.com/"))
        assertFalse(Links.needsRewrite("https://gtafits.com/outfits"))
        assertTrue(Links.needsRewrite("https://www.gtafits.com/outfits"))
    }

    @Test fun tabs() {
        assertEquals(Tab.STORES, Links.tabFor("https://gtafits.com/stores/638874329"))
        assertEquals(Tab.STORES, Links.tabFor("https://gtafits.com/stores"))
        assertEquals(Tab.MAP, Links.tabFor("https://gtafits.com/map"))
        assertEquals(Tab.OUTFITS, Links.tabFor("https://gtafits.com/outfit/abc"))
        assertEquals(Tab.OUTFITS, Links.tabFor("garbage"))
    }

    @Test fun extract() {
        assertEquals("https://gtafits.com/outfit/9", Links.extractGtafitsUrl("look at this https://www.gtafits.com/outfit/9 lol"))
        assertNull(Links.extractGtafitsUrl("nothing here https://example.com"))
        assertNull(Links.extractGtafitsUrl(null))
    }

    @Test fun extractDropsTrailingPunctuation() {
        assertEquals("https://gtafits.com/stores/1", Links.extractGtafitsUrl("(see https://gtafits.com/stores/1)"))
        assertEquals("https://gtafits.com/outfit/9", Links.extractGtafitsUrl("this one: https://gtafits.com/outfit/9."))
        assertEquals("https://gtafits.com/outfit/9", Links.extractGtafitsUrl("\"https://gtafits.com/outfit/9\","))
    }

    @Test fun adHosts() {
        assertTrue(Links.isAd("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=x"))
        assertTrue(Links.isAd("https://googleads.g.doubleclick.net/pagead/ads?x"))
        assertTrue(Links.isAd("https://tpc.googlesyndication.com/sodar/x.js"))
        assertTrue(Links.isAd("https://ep1.adtrafficquality.google/getconfig"))
        assertFalse(Links.isAd("https://gtafits.com/outfits"))
        assertFalse(Links.isAd("https://fonts.googleapis.com/css"))
        assertFalse(Links.isAd("https://notdoubleclick.net/"))
        assertFalse(Links.isAd("garbage"))
    }
}
