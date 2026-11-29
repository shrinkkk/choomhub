package com.choomhub.app.feature.focus

import com.choomhub.app.domain.model.CatActivity
import com.choomhub.app.domain.model.CatOuting
import com.choomhub.app.domain.model.CatRules
import com.choomhub.app.domain.model.CoupleNames
import com.choomhub.app.domain.model.FocusContext
import com.choomhub.app.domain.model.FocusRoomData
import com.choomhub.app.domain.model.FocusRules
import com.choomhub.app.domain.model.FocusSession
import com.choomhub.app.domain.model.FocusState
import com.choomhub.app.domain.model.FocusTotals
import com.choomhub.app.domain.model.PointAward
import com.choomhub.app.domain.model.PointsRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

class FocusRulesTest {
    private val t0 = Instant.parse("2026-11-25T10:00:00Z")
    private val wed = LocalDate.of(2026, 11, 25)
    private fun mins(m: Long) = Duration.ofMinutes(m).toMillis()

    @Test
    fun theStopwatchHoldsStillOnABreakAndPicksUpAfter() {
        val entered = FocusRules.enter(FocusSession(), FocusTotals(), t0).session
        assertEquals(FocusState.Focusing, entered.state)
        val onBreak = FocusRules.startBreak(entered, FocusTotals(), 10, t0.plusSeconds(1500), wed)
        assertEquals(mins(25), onBreak.session.bankedMs)
        assertEquals(t0.plusSeconds(2100), onBreak.session.breakEndsAt)
        // Twenty minutes on the beanbag change nothing.
        assertEquals(mins(25), FocusRules.sessionMs(onBreak.session, t0.plusSeconds(2700)))
        assertEquals(-mins(5), FocusRules.breakLeftMs(onBreak.session, t0.plusSeconds(2400)))
        val back = FocusRules.resume(onBreak.session, onBreak.totals, t0.plusSeconds(2700)).session
        assertEquals(mins(30), FocusRules.sessionMs(back, t0.plusSeconds(3000)))
    }

    @Test
    fun totalsCountEachStretchAndTheWeekStartsOnMonday() {
        val s = FocusSession(FocusState.Focusing, 0, t0)
        val last = FocusTotals(totalMs = mins(600), weekMs = mins(120), weekStart = LocalDate.of(2026, 11, 16))
        val left = FocusRules.leave(s, last, t0.plusSeconds(1800), wed)
        assertEquals(mins(630), left.totals.totalMs)
        assertEquals(mins(30), left.totals.weekMs) // last week's 120 don't carry over
        assertEquals(LocalDate.of(2026, 11, 23), left.totals.weekStart)
        assertEquals(FocusState.Away, left.session.state)
        assertEquals(0L, FocusTotals(weekMs = 5, weekStart = LocalDate.of(2026, 11, 16)).weekMsAt(wed))
    }

    @Test
    fun todayStartsAfreshEachDayAndCountsTheStretchInProgress() {
        val s = FocusSession(FocusState.Focusing, 0, t0)
        val yesterday = FocusTotals(totalMs = mins(600), dayMs = mins(90), day = wed.minusDays(1))
        val left = FocusRules.leave(s, yesterday, t0.plusSeconds(1800), wed)
        assertEquals(mins(30), left.totals.dayMs)
        assertEquals(wed, left.totals.day)
        val again = FocusRules.leave(s, left.totals, t0.plusSeconds(600), wed)
        assertEquals(mins(40), again.totals.dayMs)
        // Live: what's banked today plus the stretch so far.
        assertEquals(mins(70), FocusRules.todayMs(s, again.totals, t0.plusSeconds(1800), wed))
        assertEquals(mins(30), FocusRules.todayMs(s, again.totals, t0.plusSeconds(1800), wed.plusDays(1)))
    }

    @Test
    fun whatYoureFocusingOnIsOneTidyLineThatStaysForNextTime() {
        assertEquals("ch 3 notes", FocusRules.cleanFocusingOn("  ch 3\n  notes "))
        assertNull(FocusRules.cleanFocusingOn("   "))
        assertEquals(FocusRules.MAX_FOCUSING_ON, FocusRules.cleanFocusingOn("x".repeat(80))!!.length)
        val s = FocusRules.setFocusingOn(FocusSession(FocusState.Focusing, 0, t0), FocusTotals(), "thesis").session
        val left = FocusRules.leave(s, FocusTotals(), t0.plusSeconds(60), wed).session
        assertEquals("thesis", left.focusingOn)
        assertEquals("thesis", FocusRules.enter(left, FocusTotals(), t0.plusSeconds(120)).session.focusingOn)
    }

    @Test
    fun togetherSoFarCountsTheOverlapInProgress() {
        val me = FocusSession(FocusState.Focusing, 0, t0)
        val them = FocusSession(FocusState.Focusing, 0, t0.plusSeconds(600))
        val totals = FocusTotals(totalMs = mins(100), togetherMs = mins(50))
        val now = t0.plusSeconds(1800)
        assertEquals(mins(70), FocusRules.togetherSoFarMs(me, totals, them, now))
        assertEquals(mins(50), FocusRules.toNextBonusMs(mins(70), totals, rate = 1))
        assertEquals(mins(10), FocusRules.toNextBonusMs(mins(70), totals, rate = 3))
        assertEquals(mins(50), FocusRules.togetherSoFarMs(FocusSession(), totals, them, now))
        assertEquals(0.25f, FocusRules.pointProgress(mins(45), rate = 1), 0.001f)
        assertEquals(0.25f, FocusRules.pointProgress(mins(15), rate = 3), 0.001f)
    }

    @Test
    fun everyFullHourIsOnePoint() {
        val s = FocusSession(FocusState.Focusing, 0, t0)
        val first = FocusRules.startBreak(s, FocusTotals(), 5, t0.plusSeconds(50 * 60), wed)
        assertEquals(0, first.points)
        val again = FocusRules.leave(FocusSession(FocusState.Focusing, mins(50), t0), first.totals, t0.plusSeconds(25 * 60), wed)
        assertEquals(1, again.points)
        assertEquals(1, again.totals.pointHours)
        val long = FocusRules.leave(FocusSession(FocusState.Focusing, 0, t0), again.totals, t0.plusSeconds(3 * 3600), wed)
        assertEquals(3, long.points)
    }

    @Test
    fun atThreeAnHourAPointComesEveryTwentyMinutes() {
        val ctx = FocusContext(rate = 3)
        val s = FocusSession(FocusState.Focusing, 0, t0, startTotalMs = 0)
        // 50 minutes, then a break: two points, 40 minutes paid, 10 to the next.
        val first = FocusRules.startBreak(s, FocusTotals(), 5, t0.plusSeconds(50 * 60), wed, ctx)
        assertEquals(2, first.points)
        assertEquals(mins(40), first.totals.paidMs)
        val back = FocusSession(FocusState.Focusing, mins(50), t0.plusSeconds(55 * 60), startTotalMs = 0)
        val atStart = FocusRules.summary(back, first.totals, t0.plusSeconds(55 * 60), rate = 3)
        assertEquals(2, atStart.points)
        assertEquals(mins(10), atStart.toNextPointMs)
        // 15 more minutes: 65 in all is three points this session, 15 minutes to the fourth.
        val later = FocusRules.summary(back, first.totals, t0.plusSeconds(70 * 60), rate = 3)
        assertEquals(3, later.points)
        assertEquals(mins(15), later.toNextPointMs)
        val left = FocusRules.leave(back, first.totals, t0.plusSeconds(70 * 60), wed, ctx)
        assertEquals(1, left.points)
        assertEquals(mins(60), left.totals.paidMs)
        assertEquals(1, left.totals.pointHours) // a full hour for the cat's coins
        assertEquals(1, left.hours)
    }

    @Test
    fun theRateIsExplainedInSlices() {
        assertEquals("Every 20 minutes in the focus room earns a point (3 an hour).", FocusRules.rateRules(3).first())
        assertEquals("Every full hour in the focus room earns a point (1 an hour).", FocusRules.rateRules(1).first())
        assertEquals("Every 9 minutes or so in the focus room earns a point (7 an hour).", FocusRules.rateRules(7).first())
    }

    @Test
    fun theAgreedRateSetsThePointsAndZeroTurnsThemOff() {
        val s = FocusSession(FocusState.Focusing, 0, t0)
        val three = FocusRules.leave(s, FocusTotals(), t0.plusSeconds(2 * 3600), wed, FocusContext(rate = 3))
        assertEquals(6, three.points)
        assertEquals(2, three.hours)
        val off = FocusRules.leave(s, FocusTotals(), t0.plusSeconds(2 * 3600), wed, FocusContext(rate = 0))
        assertEquals(0, off.points)
        assertEquals(2, off.hours) // the cat's coins still come
        assertEquals(2, off.totals.pointHours)
        assertEquals(mins(120), off.totals.paidMs) // and the time doesn't pile up for later
    }

    @Test
    fun togetherTimeCountsDouble() {
        // You focus 10:00-12:00; they were at their desk 9:30-10:45 (finished) and again from 11:30.
        val them = FocusSession(
            FocusState.Focusing,
            focusSince = t0.plusSeconds(90 * 60),
            recent = listOf(t0.minusSeconds(30 * 60).toEpochMilli()..t0.plusSeconds(45 * 60).toEpochMilli()),
        )
        val me = FocusSession(FocusState.Focusing, 0, t0)
        val end = t0.plusSeconds(2 * 3600)
        assertEquals(mins(75), FocusRules.togetherMs(t0.toEpochMilli(), end.toEpochMilli(), them, end))
        val left = FocusRules.leave(me, FocusTotals(togetherMs = mins(20)), end, wed, FocusContext(rate = 2, partner = them))
        // Two hours at 2 (a point each half hour), plus three half hours of together time (20 + 75 min).
        assertEquals(mins(95), left.totals.togetherMs)
        assertEquals(mins(90), left.totals.togetherPaidMs)
        assertEquals(4 + 3, left.points)
        // Your finished stretch is kept for their phone to see.
        assertEquals(listOf(t0.toEpochMilli()..end.toEpochMilli()), left.session.recent)
        assertEquals(FocusState.Away, left.session.state)
    }

    @Test
    fun overlappingStretchesNeverCountTwice() {
        val them = FocusSession(recent = listOf(0L..100L, 50L..150L, 140L..160L))
        assertEquals(160L, FocusRules.togetherMs(0, 1000, them, Instant.ofEpochMilli(1000)))
    }

    @Test
    fun aForgottenSessionCountsTwelveHoursAtMost() {
        val s = FocusSession(FocusState.Focusing, 0, t0)
        assertEquals(Duration.ofHours(12).toMillis(), FocusRules.sessionMs(s, t0.plus(Duration.ofDays(3))))
    }

    @Test
    fun extendingAnOverBreakCountsFromNow() {
        val b = FocusSession(FocusState.OnBreak, mins(20), null, t0)
        assertEquals(t0.plusSeconds(1000 + 300), FocusRules.extendBreak(b, FocusTotals(), 5, t0.plusSeconds(1000)).session.breakEndsAt)
        assertEquals(t0.plusSeconds(600), FocusRules.extendBreak(b, FocusTotals(), 10, t0.minusSeconds(60)).session.breakEndsAt)
    }

    @Test
    fun labels() {
        assertEquals("1:02:33", FocusRules.stopwatch(3_753_000))
        assertEquals("4:12", FocusRules.countdown(251_500))
        assertEquals("+1:05", FocusRules.countdown(-65_000))
        assertEquals("6.5", FocusRules.hours(mins(390)))
        assertEquals("41", FocusRules.hours(mins(41 * 60 + 20)))
        assertNull(FocusRules.breakLeftMs(FocusSession(), t0))
    }

    @Test
    fun jamLinksAreCleanedUp() {
        assertEquals("https://open.spotify.com/socialsession/x", FocusRules.cleanJamUrl("  open.spotify.com/socialsession/x "))
        assertEquals("https://music.youtube.com/watch?v=1", FocusRules.cleanJamUrl("https://music.youtube.com/watch?v=1"))
        assertNull(FocusRules.cleanJamUrl("not a link"))
        assertNull(FocusRules.cleanJamUrl("hello"))
    }

    @Test
    fun theCatIsOutForAMinuteAndTheWalkBothWays() {
        val trip = CatOuting(CatActivity.Windowsill, t0)
        assertTrue(CatRules.isOut(trip, t0.toEpochMilli() + 30_000))
        assertTrue(CatRules.isOut(trip, t0.toEpochMilli() + 63_000))
        assertTrue(!CatRules.isOut(trip, t0.toEpochMilli() + 66_000))
        assertTrue(!CatRules.isOut(null, t0.toEpochMilli()))
    }

    @Test
    fun leavingSaysWhatTheSessionCameTo() {
        // A first session: 20 minutes banked before a break, then 70 more. 1.5 h is 1 point, 30 min to the next.
        val s = FocusSession(FocusState.Focusing, mins(20), t0, breakMs = mins(12), startTotalMs = 0)
        val sum = FocusRules.summary(s, FocusTotals(totalMs = mins(20)), t0.plusSeconds(70 * 60))
        assertEquals(mins(90), sum.focusMs)
        assertEquals(mins(12), sum.breakMs)
        assertEquals(1, sum.points)
        assertEquals(mins(30), sum.toNextPointMs)
        assertEquals("1 h 30 min", FocusRules.duration(mins(90)))
        assertEquals("12 min", FocusRules.duration(mins(12)))
    }

    @Test
    fun theCatPicksTheLapOfWhoeverFocusedMoreThisWeek() {
        val names = CoupleNames(partnerName = "Wren", myName = "Rook", myRole = PointsRole.GoodBoy)
        val totals = FocusTotals(weekMs = mins(600), weekStart = LocalDate.of(2026, 11, 23))
        val room = FocusRoomData(
            me = FocusSession(FocusState.OnBreak, 0, null, t0.plusSeconds(300)),
            partner = FocusSession(FocusState.OnBreak, 0, null, t0.plusSeconds(300)),
            myTotals = totals,
        )
        val scene = roomScene(room, names, t0, wed)
        assertEquals("Rook", scene.him.name)
        assertEquals(CatSpot.HisLap, catSpot(scene, 0))
        assertEquals(CatSpot.HerLap, catSpot(scene.copy(him = scene.him.copy(spot = Spot.Desk)), 0))
        assertEquals(CatSpot.Bed, catSpot(scene.copy(him = scene.him.copy(spot = Spot.Desk), her = scene.her.copy(spot = Spot.Desk)), 0))
    }

    @Test
    fun everySoundStaysInRangeAndIsHeard() {
        AmbientKind.entries.forEach { kind ->
            val synth = kind.synth(Random(1))
            var loudest = 0f
            repeat(300_000) {
                val v = synth.next()
                assertTrue("$kind out of range", v in -1f..1f)
                loudest = maxOf(loudest, kotlin.math.abs(v))
            }
            assertTrue("$kind is silent", loudest > 0.05f)
        }
    }

    @Test
    fun theLaptopSaysHowYouBothAreDoing() {
        val now = t0.plusSeconds(3000)
        val room = FocusRoomData(
            me = FocusSession(FocusState.Focusing, 0, t0, focusingOn = "thesis"),
            partner = FocusSession(FocusState.Focusing, 0, t0.plusSeconds(600)),
            myTotals = FocusTotals(totalMs = mins(30), dayMs = mins(30), day = wed),
            partnerTotals = FocusTotals(totalMs = mins(200), dayMs = mins(60), day = wed),
        )
        val names = CoupleNames(partnerName = "Wren", myName = "Rook", myRole = PointsRole.GoodBoy)
        val awards = listOf(
            PointAward("a", toMe = true, amount = 2, reason = FocusRules.POINTS_REASON, at = t0),
            PointAward("b", toMe = true, amount = 5, reason = "being lovely", at = t0),
            PointAward("c", toMe = false, amount = 3, reason = FocusRules.POINTS_REASON, at = t0),
        )
        val ui = laptopUi(room, names, awards, goalHours = 3, breakNudge = true, now, wed, java.time.LocalTime.of(22, 5), is24Hour = false)
        assertEquals("10:05 pm", ui.clock)
        assertEquals("thesis", ui.focusingOn)
        // 30 banked + 50 now = 80 minutes: the next point is 40 minutes off.
        assertEquals("40 min to your next point", ui.nextPoint)
        assertEquals("Wren is focusing too · 0:40:00", ui.partnerLine)
        assertEquals("together 40 min · bonus point in 20 min", ui.togetherLine)
        assertEquals(listOf("1.3h", "1.7h"), ui.scores[0].let { listOf(it.mine, it.theirs) })
        assertEquals(listOf("2", "3"), ui.scores[2].let { listOf(it.mine, it.theirs) })
        assertEquals("today's goal · 1.3h / 3h", ui.goalLine)
        assertEquals("50 min without a break · maybe stretch?", ui.nudge)
        // They step away: no together line, and the nudge stays off unless it's asked for.
        val alone = laptopUi(room.copy(partner = FocusSession()), names, awards, 1, breakNudge = false, now, wed, java.time.LocalTime.of(9, 0), is24Hour = true)
        assertEquals("09:00", alone.clock)
        assertEquals("Wren isn't in the room", alone.partnerLine)
        assertNull(alone.togetherLine)
        assertNull(alone.nudge)
        assertEquals("goal met · 1.3h / 1h", alone.goalLine)
    }
}
