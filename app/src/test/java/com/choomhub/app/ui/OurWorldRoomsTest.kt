package com.choomhub.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Size
import com.choomhub.app.feature.world.constellation.starPoints
import com.choomhub.app.domain.model.MeetupPlace
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.choomhub.app.MainActivity
import com.choomhub.app.core.navigation.TopLevelDestination
import com.choomhub.app.data.di.MeetupModule
import com.choomhub.app.data.di.MoodModule
import com.choomhub.app.data.di.ProfileModule
import com.choomhub.app.data.di.PushModule
import com.choomhub.app.data.di.SnapModule
import com.choomhub.app.data.meetuplog.LocalMeetupLogRepository
import com.choomhub.app.data.song.LocalSongRepository
import com.choomhub.app.domain.model.CoupleNames
import com.choomhub.app.domain.model.MeetupLog
import com.choomhub.app.domain.model.MeetupPhoto
import com.choomhub.app.domain.model.PointsRole
import com.choomhub.app.domain.model.SharedSong
import com.choomhub.app.domain.model.SongPair
import com.choomhub.app.domain.repository.GestureRepository
import com.choomhub.app.domain.repository.MeetupLogRepository
import com.choomhub.app.domain.repository.MeetupRepository
import com.choomhub.app.domain.repository.MoodRepository
import com.choomhub.app.domain.repository.NotificationRepository
import com.choomhub.app.domain.repository.Notifier
import com.choomhub.app.domain.repository.PointsRepository
import com.choomhub.app.domain.repository.ProfileRepository
import com.choomhub.app.domain.repository.SnapRepository
import com.choomhub.app.domain.repository.SongRepository
import com.choomhub.app.testing.DisableAmbientAnimationsRule
import com.choomhub.app.testing.FakeGestureRepository
import com.choomhub.app.testing.FakeMeetupRepository
import com.choomhub.app.testing.FakeMoodRepository
import com.choomhub.app.testing.FakeNotificationRepository
import com.choomhub.app.testing.FakeNotifier
import com.choomhub.app.testing.FakePointsRepository
import com.choomhub.app.testing.FakeProfileRepository
import com.choomhub.app.testing.FakeSnapRepository
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Our World's rooms in the real app: the cabinet, the sky, the shelf and the atlas. */
@RunWith(AndroidJUnit4::class)
@HiltAndroidTest
@UninstallModules(ProfileModule::class, MeetupModule::class, PushModule::class, MoodModule::class, SnapModule::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class OurWorldRoomsTest {
    @BindValue @JvmField val pointsRepository: PointsRepository = FakePointsRepository()
    @BindValue @JvmField val snapRepository: SnapRepository = FakeSnapRepository()
    @BindValue @JvmField val moodRepository: MoodRepository = FakeMoodRepository()
    @BindValue @JvmField val gestureRepository: GestureRepository = FakeGestureRepository()
    @BindValue @JvmField val notifier: Notifier = FakeNotifier()
    @BindValue @JvmField val notificationRepository: NotificationRepository = FakeNotificationRepository()
    @BindValue @JvmField val profileRepository: ProfileRepository = FakeProfileRepository(CoupleNames(partnerName = "Wren", myName = null, myRole = PointsRole.GoodBoy))
    @BindValue @JvmField val meetupRepository: MeetupRepository = FakeMeetupRepository()

    @Inject lateinit var logs: MeetupLogRepository
    @Inject lateinit var songs: SongRepository

    private val hiltRule = HiltAndroidRule(this)
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(hiltRule).around(DisableAmbientAnimationsRule()).around(composeRule)

    private val local get() = logs as LocalMeetupLogRepository

    @Before
    fun openOurWorld() {
        hiltRule.inject()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home_list").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag(TopLevelDestination.OurWorld.testTag).performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("screen_our_world").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun open(tag: String) {
        composeRule.onNodeWithTag("our_world_list").performScrollToNode(hasTestTag(tag))
        composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
    }

    private fun seed(vararg m: MeetupLog) {
        local.meetups.value = m.toList()
        composeRule.waitForIdle()
    }

    /** Lets the screen's "save after a pause" timers run. */
    private fun pause() {
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        composeRule.waitForIdle()
    }

    private fun waitFor(tag: String) = composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun aLiveMeetupStartsCountingAndStops() {
        open("world_cabinet")
        waitFor("screen_cabinet")
        composeRule.onNodeWithTag("cabinet_log").performClick()
        composeRule.onNodeWithTag("cabinet_live").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_stop").assertIsDisplayed()
        assertTrue(local.meetups.value.single().live)

        composeRule.onNodeWithTag("meetup_stop").performClick()
        composeRule.waitUntil(5_000) { !local.meetups.value.single().live }
        composeRule.onNodeWithTag("meetup_hours").assertIsDisplayed()
    }

    @Test
    fun aPastMeetupTakesTypedInTime() {
        open("world_cabinet")
        waitFor("screen_cabinet")
        composeRule.onNodeWithTag("cabinet_log").performClick()
        composeRule.onNodeWithTag("cabinet_past").performClick()
        waitFor("date_panel")
        composeRule.onNodeWithTag("date_ok").performClick()
        waitFor("screen_meetup")
        val m = local.meetups.value.single()
        assertEquals(false, m.live)

        composeRule.onNodeWithTag("meetup_hours").performTextInput("3")
        composeRule.onNodeWithTag("meetup_minutes").performTextInput("20")
        // No button: it saves itself a moment after typing stops.
        pause()
        composeRule.waitUntil(5_000) { local.meetups.value.single().minutes == 200 }
        composeRule.onNodeWithText("Saved: 3h 20m").assertExists()
    }

    @Test
    fun pinningTakesTheTimeJustTyped() {
        open("world_cabinet")
        waitFor("screen_cabinet")
        composeRule.onNodeWithTag("cabinet_log").performClick()
        composeRule.onNodeWithTag("cabinet_past").performClick()
        waitFor("date_panel")
        composeRule.onNodeWithTag("date_ok").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_hours").performTextInput("2")
        // Straight to pin, no pause.
        composeRule.onNodeWithTag("meetup_done").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        runCatching { composeRule.waitUntil(5_000) { local.meetups.value.single().minutes == 120 } }.onFailure { throw AssertionError("saved: " + local.meetups.value) }
    }

    @Test
    fun photosReorderAndTheFrontOneIsTheCover() {
        seed(MeetupLog("m1", LocalDate.of(2026, 11, 2), minutes = 90, photos = listOf(MeetupPhoto("a", null), MeetupPhoto("b", null), MeetupPhoto("c", null)), createdAt = Instant.now()))
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        // A finished date opens to look at; EDIT opens the editor.
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")

        // Hold the third photo and drag it onto the first: it becomes the cover.
        composeRule.onNodeWithTag("meetup_photo_2").performScrollTo()
        val first = composeRule.onNodeWithTag("meetup_photo_0").fetchSemanticsNode().boundsInRoot
        val third = composeRule.onNodeWithTag("meetup_photo_2").fetchSemanticsNode().boundsInRoot
        val target = first.center - third.topLeft
        composeRule.onNodeWithTag("meetup_photo_2").performTouchInput {
            down(center)
            advanceEventTime(1_000)
            moveTo((center + target) / 2f, delayMillis = 50)
            moveTo(target, delayMillis = 50)
            up()
        }
        composeRule.waitUntil(5_000) { local.meetups.value.single().photoIds == listOf("c", "a", "b") }

        // The cross asks first, then takes it out.
        composeRule.onNodeWithTag("meetup_photo_remove_1").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("photo_remove_confirm")
        composeRule.onNodeWithText("Take it out", ignoreCase = true).performClick()
        composeRule.waitUntil(5_000) { local.meetups.value.single().photoIds == listOf("c", "b") }
    }

    @Test
    fun theSkyOpensFromThePreviewAndAStarZoomsToItsDate() {
        seed(
            MeetupLog("m1", LocalDate.of(2026, 10, 4), minutes = 150, places = listOf(MeetupPlace("Lodhi Garden")), note = "the ducks", createdAt = Instant.now()),
            MeetupLog("m2", LocalDate.of(2026, 11, 2), minutes = 60, createdAt = Instant.now()),
        )
        composeRule.onNodeWithTag("world_sky").performClick()
        waitFor("screen_constellation")
        // No tab bar over the sky.
        assertTrue(composeRule.onAllNodesWithTag(TopLevelDestination.OurWorld.testTag).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("2 dates · 3 hours together").assertIsDisplayed()

        // Tap the first (oldest) star where it's drawn.
        val sky = composeRule.onNodeWithTag("constellation_sky").fetchSemanticsNode().size
        val star = starPoints(2, Size(sky.width.toFloat(), sky.height.toFloat()))[0]
        composeRule.onNodeWithTag("constellation_sky").performTouchInput { click(star) }
        waitFor("star_overview")
        composeRule.onNodeWithText("4 October 2026").assertIsDisplayed()
        composeRule.onNodeWithText("2h 30m together · Lodhi Garden").assertIsDisplayed()
        composeRule.onNodeWithText("the ducks").assertIsDisplayed()

        // Back zooms out first, then leaves.
        composeRule.onNodeWithTag("constellation_back").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("star_overview").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("screen_constellation").assertIsDisplayed()

        composeRule.onNodeWithTag("constellation_sky").performTouchInput { click(star) }
        waitFor("star_open")
        composeRule.onNodeWithTag("star_open").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithText("Lodhi Garden").assertExists()
    }

    @Test
    fun theShelfShowsBothSongsAndFiltersBySender() {
        (songs as LocalSongRepository).songs.value = SongPair(
            mine = SharedSong("4uLU6hMCjMI75M1A2tKUQC", "Sent by me", "Someone", null, Instant.parse("2026-11-20T10:00:00Z"), 9),
            theirs = SharedSong("7GhIk7Il098yCjg4BQjzvb", "Sent by Wren", "Somebody", null, Instant.parse("2026-11-21T10:00:00Z"), null),
            loaded = true,
        )
        open("world_shelf")
        waitFor("screen_shelf")
        composeRule.onNodeWithText("Sent by me").assertIsDisplayed()
        composeRule.onNodeWithText("Sent by Wren").assertIsDisplayed()

        composeRule.onNodeWithTag("shelf_theirs").performClick()
        composeRule.onNodeWithTag("shelf_theirs").assertIsSelected()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Sent by me").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("Sent by Wren").assertIsDisplayed()

        composeRule.onNodeWithTag("shelf_mine").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Sent by Wren").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aRecordsTagAsksBeforeSpotifyAndTheRecordItselfDoesNothing() {
        (songs as LocalSongRepository).songs.value = SongPair(
            mine = null,
            theirs = SharedSong("7GhIk7Il098yCjg4BQjzvb", "Sent by Wren", "Somebody", null, Instant.parse("2026-11-21T10:00:00Z"), null),
            loaded = true,
        )
        open("world_shelf")
        waitFor("screen_shelf")
        val activity = org.robolectric.Shadows.shadowOf(composeRule.activity)
        val tagged = { prefix: String ->
            androidx.compose.ui.test.SemanticsMatcher("tag starting $prefix") {
                it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith(prefix) == true
            }
        }

        // The record: nothing happens.
        composeRule.onNode(tagged("record_") and !tagged("record_tag_")).performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("shelf_play_ask").fetchSemanticsNodes().isEmpty())
        assertEquals(null, activity.peekNextStartedActivity())

        // Its tag asks first; "not now" leaves Spotify shut.
        composeRule.onNode(tagged("record_tag_")).performClick()
        waitFor("shelf_play_ask")
        composeRule.onNodeWithText("“Sent by Wren” by Somebody opens in Spotify.").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_dismissive").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("shelf_play_ask").fetchSemanticsNodes().isEmpty())
        assertEquals(null, activity.peekNextStartedActivity())

        // Yes opens it.
        composeRule.onNode(tagged("record_tag_")).performClick()
        waitFor("shelf_play_ask")
        composeRule.onNodeWithTag("dialog_confirm").performClick()
        composeRule.waitUntil(5_000) { activity.peekNextStartedActivity() != null }
        assertEquals("https://open.spotify.com/track/7GhIk7Il098yCjg4BQjzvb", activity.nextStartedActivity.dataString)
    }

    @Test
    fun theAtlasShowsPinnedDates() {
        seed(MeetupLog("m1", LocalDate.of(2026, 10, 4), minutes = 150, places = listOf(MeetupPlace("Lodhi Garden", 28.5931, 77.2197)), createdAt = Instant.now()))
        composeRule.onNodeWithTag("our_world_list").performScrollToNode(hasTestTag("world_atlas"))
        composeRule.onNodeWithText("1 place in Delhi").assertIsDisplayed()
        open("world_atlas")
        waitFor("screen_atlas")
        composeRule.onNodeWithTag("atlas_map").assertIsDisplayed()
    }

    @Test
    fun aFinishedDateOpensToLookAtWithItsRoute() {
        seed(
            MeetupLog(
                "m1", LocalDate.of(2026, 10, 4), minutes = 340,
                places = listOf(MeetupPlace("Lodhi Garden", 28.5931, 77.2197), MeetupPlace("Khan Market", 28.6003, 77.2270, "Middle Lane, Khan Market, New Delhi 110003"), MeetupPlace("a chai stall")),
                note = "the ducks", firsts = listOf("rowing boat", "sushi"), did = setOf(com.choomhub.app.domain.model.MeetupActivity.Other), extras = listOf("karaoke"), createdAt = Instant.now(),
            ),
        )
        open("world_cabinet")
        waitFor("specimen_m1")
        // The label shows only the first place.
        composeRule.onNodeWithText("Lodhi Garden").assertExists()
        assertTrue(composeRule.onAllNodesWithText("Khan Market").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("view_together").assertTextEquals("5h 40m together")
        // The stops, in order, at the top.
        composeRule.onNodeWithTag("view_places").assertExists()
        composeRule.onNodeWithContentDescription("Places: 1 Lodhi Garden, 2 Khan Market, 3 a chai stall").assertExists()
        composeRule.onNodeWithText("Middle Lane").assertExists()
        // No food logged: no food section.
        assertTrue(composeRule.onAllNodesWithText("WHAT WE ATE").fetchSemanticsNodes().isEmpty())
        // A stop opens a Google search for exactly that place.
        composeRule.onNodeWithTag("view_place_1").performClick()
        composeRule.waitUntil(5_000) { org.robolectric.Shadows.shadowOf(composeRule.activity).peekNextStartedActivity() != null }
        assertEquals(
            "https://www.google.com/search?q=Khan+Market%2C+Middle+Lane%2C+Khan+Market%2C+New+Delhi+110003",
            org.robolectric.Shadows.shadowOf(composeRule.activity).nextStartedActivity.dataString,
        )
        composeRule.onNodeWithText("rowing boat").assertExists()
        composeRule.onNodeWithText("sushi").assertExists()
        composeRule.onNodeWithText("KARAOKE").assertExists()
        // Nothing to type into here.
        assertTrue(composeRule.onAllNodesWithTag("meetup_place").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aDateTakesSeveralPlacesInOrder() {
        seed(MeetupLog("m1", LocalDate.of(2026, 10, 4), minutes = 60, createdAt = Instant.now()))
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_place").performTextInput("Lodhi Garden")
        pause()
        composeRule.waitUntil(5_000) { local.meetups.value.single().places.map { it.name } == listOf("Lodhi Garden") }
        composeRule.onNodeWithTag("meetup_add_place").performScrollTo().performClick()
        composeRule.onNodeWithTag("meetup_place_1").performScrollTo().performTextInput("Khan Market")
        pause()
        composeRule.waitUntil(5_000) { local.meetups.value.single().places.map { it.name } == listOf("Lodhi Garden", "Khan Market") }
        composeRule.onNodeWithTag("meetup_place_remove_0").performScrollTo().performClick()
        composeRule.waitUntil(5_000) { local.meetups.value.single().places.map { it.name } == listOf("Khan Market") }
    }

    @Test
    fun aPhotoDraggedSlowlyPastOthersStaysWhereItsDropped() {
        seed(MeetupLog("m1", LocalDate.of(2026, 11, 2), minutes = 90, photos = listOf(MeetupPhoto("a", null), MeetupPhoto("b", null), MeetupPhoto("c", null)), createdAt = Instant.now()))
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_photo_2").performScrollTo()
        val first = composeRule.onNodeWithTag("meetup_photo_0").fetchSemanticsNode().boundsInRoot
        val third = composeRule.onNodeWithTag("meetup_photo_2").fetchSemanticsNode().boundsInRoot
        val step = (third.center - first.center) / 16f
        // The first photo, held and walked over the second to the third in small steps, the
        // screen laying out between each (as it does under a finger).
        composeRule.onNodeWithTag("meetup_photo_0").performTouchInput {
            down(center)
            advanceEventTime(1_000)
            moveBy(androidx.compose.ui.geometry.Offset(1f, 0f))
        }
        repeat(16) {
            composeRule.onNodeWithTag("meetup_photos").performTouchInput { moveBy(step, delayMillis = 16) }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("meetup_photos").performTouchInput { up() }
        composeRule.waitUntil(5_000) { local.meetups.value.single().photoIds == listOf("b", "c", "a") }
    }

    @Test
    fun placesDragIntoANewOrder() {
        seed(
            MeetupLog(
                "m1", LocalDate.of(2026, 10, 4), minutes = 60, createdAt = Instant.now(),
                places = listOf(MeetupPlace("Lodhi Garden", 28.5931, 77.2197), MeetupPlace("Khan Market", 28.6003, 77.2270), MeetupPlace("India Gate", 28.6129, 77.2295)),
            ),
        )
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        // Typing in the first one, then dragging it by its handle all the way down.
        composeRule.onNodeWithTag("meetup_place").performScrollTo().performClick()
        composeRule.onNodeWithTag("meetup_place_drag_0").performScrollTo().performTouchInput {
            down(center)
            repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(0f, 100f)) }
            up()
        }
        composeRule.waitUntil(5_000) { local.meetups.value.single().places.map { it.name } == listOf("Khan Market", "India Gate", "Lodhi Garden") }
        assertEquals(28.5931, local.meetups.value.single().places.last().lat!!, 1e-9)
        // The boxes show the new order straight away: dragging took the cursor out of the box.
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("meetup_place").assertTextContains("Khan Market")
        composeRule.onNodeWithTag("meetup_place_2").assertTextContains("Lodhi Garden")
    }

    @Test
    fun onlyThePlaceBeingEditedShowsItsMapButtonsAndAStarPicksThePostcardOne() {
        seed(
            MeetupLog(
                "m1", LocalDate.of(2026, 10, 4), minutes = 60, createdAt = Instant.now(),
                places = listOf(MeetupPlace("Lodhi Garden", 28.5931, 77.2197), MeetupPlace("Khan Market", 28.6003, 77.2270)),
            ),
        )
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_find").assertExists()
        assertTrue(composeRule.onAllNodesWithTag("meetup_find_1").fetchSemanticsNodes().isEmpty())
        // Working on the second: its buttons, and the first's go.
        composeRule.onNodeWithTag("meetup_place_more_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("meetup_find_1").assertExists()
        assertTrue(composeRule.onAllNodesWithTag("meetup_find").fetchSemanticsNodes().isEmpty())
        // The second on the postcard, though it's second on the route.
        composeRule.onNodeWithTag("meetup_place_cover_1").performClick()
        composeRule.waitUntil(5_000) { local.meetups.value.single().place == "Khan Market" }
        assertEquals(listOf("Lodhi Garden", "Khan Market"), local.meetups.value.single().places.map { it.name })
    }

    @Test
    // Robolectric never settles with a text field in a pop-up at 411x891 (the song pop-up does
    // the same); a phone does. So this one runs at the default size.
    @Config(qualifiers = "xxhdpi")
    fun aPastedMapsLinkPinsThePlaceAndKeepsTheNameYouGaveIt() {
        seed(MeetupLog("m1", LocalDate.of(2026, 10, 4), minutes = 60, createdAt = Instant.now()))
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_place").performTextInput("Vishal Mall")
        pause()
        composeRule.onNodeWithTag("meetup_find").performScrollTo().performClick()
        waitFor("find_panel")
        val link = "https://www.google.com/maps/place/Vishal+Mega+Mall,+Rajouri+Garden/@28.6426,77.1180,17z/data=!8m2!3d28.6431!4d77.1203"
        composeRule.onNodeWithTag("find_link").performScrollTo().performTextInput(link)
        composeRule.onNodeWithTag("find_use_link").performScrollTo().performClick()
        // The link is read off the main thread; keep the main looper turning while it lands.
        composeRule.waitUntil(15_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            local.meetups.value.single().places.singleOrNull()?.link == link
        }
        val place = local.meetups.value.single().places.single()
        assertEquals("Vishal Mall", place.name)
        assertEquals(28.6431, place.lat!!, 1e-9)
        assertTrue(composeRule.onAllNodesWithTag("find_panel").fetchSemanticsNodes().isEmpty())
        // On the date page, the place opens a Google search for the place the link is to.
        composeRule.onNodeWithTag("meetup_done").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("view_place_0").performClick()
        composeRule.waitUntil(15_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            org.robolectric.Shadows.shadowOf(composeRule.activity).peekNextStartedActivity() != null
        }
        assertEquals("https://www.google.com/search?q=Vishal+Mega+Mall%2C+Rajouri+Garden", org.robolectric.Shadows.shadowOf(composeRule.activity).nextStartedActivity.dataString)
    }

    @Test
    fun whereWeAteTakesScoresARemarkAndShowsTheAverage() {
        seed(MeetupLog("m1", LocalDate.of(2026, 10, 4), minutes = 60, createdAt = Instant.now()))
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("food_add").performScrollTo().performClick()
        waitFor("food_editor_0")
        composeRule.onNodeWithTag("food_name_0").performScrollTo().performTextInput("California Burrito")
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("score_8") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("food_score_0"))).performScrollTo().performClick()
        composeRule.onNodeWithTag("food_remark_0").performScrollTo().performTextInput("the bowl was huge")
        pause()
        composeRule.waitUntil(5_000) {
            local.foods.value["m1"].orEmpty().singleOrNull()?.let { it.name == "California Burrito" && it.myScore == 8 && it.remark == "the bowl was huge" } == true
        }
        // Tapping your score again takes it back.
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("score_8") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("food_score_0"))).performClick()
        composeRule.waitUntil(5_000) { local.foods.value["m1"].orEmpty().single().myScore == null }
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("score_8") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("food_score_0"))).performClick()
        composeRule.waitUntil(5_000) { local.foods.value["m1"].orEmpty().single().myScore == 8 }
        // Wren scores it 9 on her phone.
        local.foods.value = local.foods.value.mapValues { (_, list) -> list.map { it.copy(theirScore = 9) } }
        composeRule.onNodeWithTag("food_their_score_0").performScrollTo().assertTextEquals("WREN'S SCORE · 9")
        composeRule.onNodeWithTag("meetup_done").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("screen_meetup_view")
        composeRule.onNodeWithText("WHAT WE ATE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("view_food_average_0", useUnmergedTree = true).assertTextEquals("8.5")
        composeRule.onNodeWithText("YOU 8 · WREN 9", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("view_food_remark_0").assertTextEquals("the bowl was huge")
    }

    @Test
    fun firstsAndYourOwnActivitiesAreSeparateLines() {
        seed(MeetupLog("m1", LocalDate.of(2026, 10, 4), minutes = 60, createdAt = Instant.now()))
        open("world_cabinet")
        waitFor("specimen_m1")
        composeRule.onNodeWithTag("specimen_m1").performClick()
        waitFor("screen_meetup_view")
        composeRule.onNodeWithTag("meetup_edit").performClick()
        waitFor("screen_meetup")
        composeRule.onNodeWithTag("meetup_first").performScrollTo().performTextInput("rowing boat")
        pause()
        composeRule.onNodeWithTag("meetup_first_add").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("meetup_first_1").performScrollTo().performTextInput("sushi")
        pause()
        composeRule.waitUntil(5_000) { local.meetups.value.single().firsts == listOf("rowing boat", "sushi") }

        composeRule.onNodeWithTag("meetup_did_other").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("meetup_extra")
        composeRule.onNodeWithTag("meetup_extra").performScrollTo().performTextInput("karaoke")
        pause()
        composeRule.waitUntil(5_000) { local.meetups.value.single().extras == listOf("karaoke") }
        // Unticking Other drops it.
        composeRule.onNodeWithTag("meetup_did_other").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(5_000) { local.meetups.value.single().extras.isEmpty() }
    }
}
