package com.onikki.app.domain.move

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacesTest {
    private val home = Place("🏠 Uy", 41.0, 69.0)
    private val uni = Place("🎓 Universitet", 41.02, 69.0)
    private fun stay(h: Int, minutes: Int, lat: Double) = Stay(h * 3_600_000L, h * 3_600_000L + minutes * 60_000L, lat, 69.0, 0)

    @Test fun nearestNamedPlace() {
        assertEquals(home, Places.at(41.0005, 69.0, listOf(home, uni))) // ~55 m
        assertNull(Places.at(41.01, 69.0, listOf(home, uni)))            // ~1.1 km from both
    }

    @Test fun totalsGroupByPlaceAndSpot() {
        val stays = listOf(stay(7, 60, 41.0), stay(9, 180, 41.0201), stay(13, 30, 41.0102), stay(15, 20, 41.0103), stay(19, 90, 41.0004))
        val t = Places.totals(stays, listOf(home, uni))
        assertEquals(listOf(uni, home, null), t.map { it.place })
        assertEquals(listOf(180L, 150L, 50L), t.map { it.minutes })
        assertEquals(2, t[2].visits)
    }

    @Test fun codecRoundTrip() {
        val list = listOf(home, Place("Ish\tjoy", 40.5, 71.25))
        assertEquals(listOf(home, Place("Ish joy", 40.5, 71.25)), Places.decode(Places.encode(list)))
        assertEquals(emptyList<Place>(), Places.decode(""))
    }
}
