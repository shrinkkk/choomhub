package com.choomhub.app.data.place

import com.choomhub.app.domain.model.FoodStop
import com.choomhub.app.domain.model.MeetupRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun thePhonesResultsComeFirstAndOpenStreetMapOnlyAddsRealMatches() {
        val phone = FoundPlace(28.6431, 77.1203, "Vishal Mall", "Najafgarh Road, Rajouri Garden, Delhi 110027")
        val enclave = FoundPlace(28.6502, 77.1201, "Vishal Enclave", "Rajouri Garden, Delhi")
        val wave = FoundPlace(28.6420, 77.1215, "Wave", "Rajouri Garden, Delhi")
        val osmMall = FoundPlace(28.6433, 77.1205, "Vishal Mega Mall", "Najafgarh Road, Rajouri Garden")
        // The phone's in its own order; only real matches from OpenStreetMap, the same spot once.
        assertEquals(listOf(phone), PlaceRules.merge(listOf(phone), listOf(enclave, wave, osmMall), "vishal mall, rajouri garden"))
        assertEquals(listOf(phone), PlaceRules.merge(listOf(phone), listOf(enclave, wave), "Vishal Mall"))
        // A chain: OpenStreetMap's outlets fill in after the phone's.
        val hut1 = FoundPlace(28.70, 77.10, "Pizza Hut", "Sector 10, Rohini")
        val hut2 = FoundPlace(28.55, 77.25, "Pizza Hut", "Nehru Place")
        val hutCafe = FoundPlace(28.60, 77.20, "Hut Cafe", "Saket")
        assertEquals(listOf(hut1, hut2), PlaceRules.merge(listOf(hut1), listOf(hut2, hutCafe), "pizza hut"))
        val many = (0 until 30).map { FoundPlace(28.5 + it * 0.01, 77.1, "Pizza Hut", null) }
        assertEquals(PlaceRules.MAX_RESULTS, PlaceRules.merge(emptyList(), many, "pizza hut").size)
    }

    @Test
    fun aMatchNeedsTheTypedWordsInItsNameOrItsArea() {
        assertTrue(PlaceRules.matches("vishal mega mall rajouri garden", FoundPlace(0.0, 0.0, "Vishal Mega Mall", "Rajouri Garden, Delhi")))
        assertFalse(PlaceRules.matches("vishal mall", FoundPlace(0.0, 0.0, "Vishal Enclave", "Rajouri Garden")))
        // The area alone isn't a match.
        assertFalse(PlaceRules.matches("rajouri garden", FoundPlace(0.0, 0.0, "Wave", "Rajouri Garden")))
        assertTrue(PlaceRules.matches("California Burrito, Delhi", FoundPlace(0.0, 0.0, "California Burrito", "Lala Lajpat Rai Marg")))
    }

    @Test
    fun aMapsLinkBecomesAGoogleSearchForThatPlace() {
        val link = "https://www.google.com/maps/place/Vishal+Mega+Mall,+Rajouri+Garden/@28.64,77.11,17z/data=!4m6!3m5!1s0x390d0363c1b2b2b3:0x2a1b3c4d5e6f7081!8m2!3d28.6431!4d77.1203"
        assertEquals("3034085076958670977", MapsLink.cid(link))
        assertEquals("https://www.google.com/search?q=Vishal+Mega+Mall%2C+Rajouri+Garden&ludocid=3034085076958670977", PlaceRules.searchFromLink(link))
        assertEquals("123456", MapsLink.cid("https://maps.google.com/?cid=123456"))
        // A bare dropped pin has nothing to search: the link as it is.
        assertEquals("https://www.google.com/maps/@28.61,77.20,15z", PlaceRules.searchFromLink("https://www.google.com/maps/@28.61,77.20,15z"))
        // An id past the top of a signed long still reads right.
        assertEquals("18446744073709551615", MapsLink.cid("https://maps.google.com/maps?q=X&ftid=0x1:0xffffffffffffffff"))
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
