package com.choomhub.app.data.place

import com.choomhub.app.domain.model.FoodStop
import com.choomhub.app.domain.model.MeetupRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaceRulesTest {

    @Test
    fun theAreaTypedToFindItStaysOutOfTheName() {
        // The phone's Geocoder found it from "california burrito rohini": the name is just the outlet.
        assertEquals("California Burrito", PlaceRules.title("california burrito rohini", null, "California Burrito, Sector 7, Rohini, Delhi 110085, India"))
        assertEquals("California Burrito", PlaceRules.title("California Burrito, Rohini", null, "Shop 12, Sector 7, Rohini, Delhi 110085"))
        // Its own name, when that's what was typed, with its own capitals.
        assertEquals("Sheesh Mahal", PlaceRules.title("sheesh mahal shalimar bagh", "Sheesh Mahal", "Shalimar Main Road, Shalimar Bagh, Delhi"))
        assertEquals("Sheesh Mahal", PlaceRules.title("sheesh mahal shalimar bagh", null, "Shalimar Main Road, Shalimar Bagh, Delhi 110088"))
        // Nothing to take off: as typed (with capitals when it was all small letters).
        assertEquals("Pizza Hut", PlaceRules.title("pizza hut", "110085", "Sector 10, Rohini, Delhi"))
        assertEquals("Big Chill Cafe", PlaceRules.title("Big Chill Cafe", null, null))
        // A name that's only area words isn't emptied.
        assertEquals("Rohini", PlaceRules.title("Rohini", null, "Sector 7, Rohini, Delhi"))
    }

    @Test
    fun aShortAddressIsTheBitThatTellsThemApart() {
        assertEquals("Sector 7, Rohini", PlaceRules.shortAddress("Sector 7, Rohini, New Delhi, Delhi 110085, India"))
        assertEquals("Lala Lajpat Rai Marg, Greater Kailash", PlaceRules.shortAddress("California Burrito, Lala Lajpat Rai Marg, Greater Kailash, Delhi, 110019", "California Burrito"))
        assertNull(PlaceRules.shortAddress(null))
        assertNull(PlaceRules.shortAddress("Delhi, India"))
    }

    @Test
    fun aGoogleSearchIsForThatExactPlace() {
        assertEquals(
            "https://www.google.com/search?q=California+Burrito%2C+Sector+7%2C+Rohini%2C+Delhi+110085",
            PlaceRules.googleSearch("California Burrito", "Sector 7, Rohini, Delhi 110085"),
        )
        // Logged before addresses were kept, and nothing found for its pin: the spot itself.
        assertEquals("https://www.google.com/search?q=Lodhi+Garden+28.59310%2C+77.21970", PlaceRules.googleSearch("Lodhi Garden", null, 28.5931, 77.2197))
        assertEquals("https://www.google.com/search?q=a+chai+stall%2C+Delhi", PlaceRules.googleSearch("a chai stall", null))
    }

    @Test
    fun photonsAnswerBecomesNamedPlaces() {
        val json = """
            {"type":"FeatureCollection","features":[
              {"type":"Feature","properties":{"name":"California Burrito","street":"Lala Lajpat Rai Marg","locality":"Greater Kailash","district":"East of Kailash","postcode":"110019"},"geometry":{"type":"Point","coordinates":[77.2432111,28.5551516]}},
              {"type":"Feature","properties":{"street":"No name here"},"geometry":{"type":"Point","coordinates":[77.1,28.6]}},
              {"type":"Feature","properties":{"name":"California Burrito","street":"Bungalow Road","locality":"Maurice Nagar"},"geometry":{"type":"Point","coordinates":[77.2079,28.6897]}}
            ]}
        """.trimIndent()
        val found = PlaceRules.photon(json)
        assertEquals(2, found.size)
        assertEquals("California Burrito", found[0].name)
        assertEquals(28.5551516, found[0].lat, 1e-6)
        assertEquals(77.2432111, found[0].lon, 1e-6)
        assertEquals("Lala Lajpat Rai Marg, Greater Kailash, East of Kailash, 110019", found[0].address)
    }

    @Test
    fun bothSearchesMergeWithoutRepeatsNearestFirst() {
        val gk = FoundPlace(28.5551, 77.2432, "California Burrito", "Greater Kailash")
        val rohini = FoundPlace(28.7158, 77.1150, "California Burrito", "Sector 7, Rohini")
        val gkAgain = FoundPlace(28.5553, 77.2434, "California Burrito", "GK, Delhi")
        assertEquals(listOf(gk, rohini), PlaceRules.merge(listOf(gk), listOf(rohini, gkAgain), near = null))
        // From Shalimar Bagh, Rohini's is nearer.
        assertEquals(listOf(rohini, gk), PlaceRules.merge(listOf(gk), listOf(rohini, gkAgain), near = 28.7168 to 77.1615))
        val many = (0 until 30).map { FoundPlace(28.5 + it * 0.01, 77.1, "Pizza Hut", null) }
        assertEquals(PlaceRules.MAX_RESULTS, PlaceRules.merge(many, emptyList(), null).size)
    }

    @Test
    fun foodScoresAverageToOneDecimal() {
        assertEquals("8.5", MeetupRules.average(listOf(8, 9)))
        assertEquals("8", MeetupRules.average(listOf(8)))
        assertEquals("7", MeetupRules.average(listOf(6, 8)))
        assertNull(MeetupRules.average(emptyList()))
        assertEquals("8.5", FoodStop("f", "Keventers", myScore = 8, theirScore = 9).average)
        assertNull(FoodStop("f", "Keventers").average)
    }

    @Test
    fun aDraggedPlaceLandsWhereItsDropped() {
        assertEquals(listOf("b", "c", "a"), MeetupRules.moved(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), MeetupRules.moved(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b", "c"), MeetupRules.moved(listOf("a", "b", "c"), 1, 1))
        assertEquals(listOf("b", "c", "a"), MeetupRules.moved(listOf("a", "b", "c"), 0, 9))
        // Rows 100, 120, 80 px tall: dragging the first down past half the next lands it second.
        val heights = mapOf(0 to 100, 1 to 120, 2 to 80)
        assertEquals(0, com.choomhub.app.feature.world.cabinet.dragTarget(0, 50f, heights, 3))
        assertEquals(1, com.choomhub.app.feature.world.cabinet.dragTarget(0, 70f, heights, 3))
        assertEquals(2, com.choomhub.app.feature.world.cabinet.dragTarget(0, 170f, heights, 3))
        assertEquals(0, com.choomhub.app.feature.world.cabinet.dragTarget(2, -200f, heights, 3))
    }
}
