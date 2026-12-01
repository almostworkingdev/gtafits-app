package com.almostworkingdev.gtafits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouritesTest {
    @Test fun toggleAddsNewestFirstAndRemoves() {
        var list = Favourites.toggle(emptyList(), "https://gtafits.com/outfit/1", "Fit 1")
        list = Favourites.toggle(list, "https://www.gtafits.com/stores/2", "Store 2")
        assertEquals(listOf("https://gtafits.com/stores/2", "https://gtafits.com/outfit/1"), list.map { it.url })
        assertTrue(Favourites.contains(list, "https://www.gtafits.com/stores/2"))

        list = Favourites.toggle(list, "https://gtafits.com/outfit/1", "ignored")
        assertEquals(listOf("https://gtafits.com/stores/2"), list.map { it.url })
        assertFalse(Favourites.contains(list, "https://gtafits.com/outfit/1"))
    }

    @Test fun jsonRoundTrip() {
        val list = listOf(Favourites.Fav("https://gtafits.com/outfit/1", "Fit \"one\""))
        assertEquals(list, Favourites.parse(Favourites.toJson(list)))
    }

    @Test fun parseToleratesGarbage() {
        assertEquals(emptyList<Favourites.Fav>(), Favourites.parse(null))
        assertEquals(emptyList<Favourites.Fav>(), Favourites.parse("nope"))
        assertEquals(emptyList<Favourites.Fav>(), Favourites.parse("[{\"title\":\"no url\"}]"))
    }

    @Test fun blankTitleFallsBackToPath() {
        assertEquals("/outfit/1", Favourites.toggle(emptyList(), "https://gtafits.com/outfit/1", " ").first().title)
    }
}
