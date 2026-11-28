package com.choomhub.app.data.place

import com.choomhub.app.domain.model.MeetupLog
import com.choomhub.app.domain.model.MeetupPlace
import com.choomhub.app.domain.model.MeetupRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MapsLinkTest {

    @Test
    fun aPlaceLinkGivesThePlacesOwnSpotNotTheMapsCentre() {
        val url = "https://www.google.com/maps/place/Vishal+Mega+Mall,+Rajouri+Garden,+New+Delhi/@28.6426,77.1180,17z/data=!3m1!4b1!4m6!3m5!1s0x390d0362:0x1f!8m2!3d28.6431!4d77.1203!16s%2Fg%2F11"
        val p = MapsLink.parse(url)
        assertEquals(28.6431, p.lat!!, 1e-9)
        assertEquals(77.1203, p.lon!!, 1e-9)
        assertEquals("Vishal Mega Mall", p.name)
        assertEquals("Rajouri Garden, New Delhi", p.address)
        assertEquals(url, p.link)
    }

    @Test
    fun otherLongLinksAreReadToo() {
        MapsLink.parse("https://www.google.com/maps/@28.61,77.20,15z").let { assertEquals(28.61, it.lat!!, 1e-9); assertNull(it.name) }
        MapsLink.parse("https://maps.google.com/?q=28.7168,77.1615").let { assertEquals(77.1615, it.lon!!, 1e-9) }
        MapsLink.parse("https://www.google.com/maps/search/?api=1&query=28.55%2C77.24").let { assertEquals(28.55, it.lat!!, 1e-9) }
        // A shared place without numbers: its name and address, but no spot.
        MapsLink.parse("https://maps.google.com/maps?q=California+Burrito,+Sector+7,+Rohini,+Delhi&ftid=0x390d01:0x9a").let {
            assertFalse(it.hasPin)
            assertEquals("California Burrito", it.name)
            assertEquals("Sector 7, Rohini, Delhi", it.address)
        }
        // The short link's own address is what gets kept, even read through where it led.
        val short = "https://maps.app.goo.gl/AbCd123"
        assertEquals(short, MapsLink.parse(short, "https://www.google.com/maps/place/X/@1.5,2.5,17z").link)
    }

    @Test
    fun onlyGoogleMapsLinksCount() {
        assertTrue(MapsLink.isMaps("https://maps.app.goo.gl/AbCd123"))
        assertTrue(MapsLink.isShort("https://maps.app.goo.gl/AbCd123"))
        assertTrue(MapsLink.isMaps("https://www.google.com/maps/place/X"))
        assertTrue(MapsLink.isMaps("https://www.google.co.in/maps/place/X"))
        assertTrue(MapsLink.isMaps("https://maps.google.com/?q=1,2"))
        assertFalse(MapsLink.isMaps("https://www.google.com/search?q=x"))
        assertFalse(MapsLink.isMaps("https://evil.example/maps/place/X"))
        assertFalse(MapsLink.isMaps("http://maps.google.com/?q=1,2"))
        // Maps' share sheet puts the name before the link.
        assertEquals("https://maps.app.goo.gl/AbCd123", MapsLink.find("Vishal Mega Mall\nhttps://maps.app.goo.gl/AbCd123"))
    }

    @Test
    fun onePlaceShowsOnThePostcard() {
        val places = listOf(MeetupPlace("Lodhi Garden"), MeetupPlace("Khan Market", cover = true), MeetupPlace("India Gate", cover = true))
        val cleaned = MeetupRules.cleanPlaces(places)
        assertEquals(listOf(false, true, false), cleaned.map { it.cover })
        assertEquals("Khan Market", MeetupLog("m", LocalDate.of(2026, 11, 2), places = cleaned).place)
        // None marked: the first.
        assertEquals("Lodhi Garden", MeetupLog("m", LocalDate.of(2026, 11, 2), places = listOf(MeetupPlace("Lodhi Garden"), MeetupPlace("Khan Market"))).place)
        // A place that's only a link is kept.
        assertEquals(1, MeetupRules.cleanPlaces(listOf(MeetupPlace("", link = "https://maps.app.goo.gl/x"))).size)
        assertNull(MeetupRules.cleanLink("http://maps.google.com"))
        assertNull(MeetupRules.cleanLink("https://a b"))
    }
}
