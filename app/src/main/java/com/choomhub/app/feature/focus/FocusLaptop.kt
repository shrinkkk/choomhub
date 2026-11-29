package com.choomhub.app.feature.focus

import com.choomhub.app.domain.model.CoupleNames
import com.choomhub.app.domain.model.FocusRoomData
import com.choomhub.app.domain.model.FocusRules
import com.choomhub.app.domain.model.FocusState
import com.choomhub.app.domain.model.PointAward
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** One row of the laptop's scoreboard: yours and theirs. */
data class LaptopScore(val label: String, val mine: String, val theirs: String)

/** What the laptop screen shows, all of it already in words. */
data class LaptopUi(
    val clock: String = "",
    val focusingOn: String? = null,
    val sessionMs: Long = 0,
    /** "36 MIN TO YOUR NEXT POINT", and how far through that hour you are (0..1). */
    val nextPoint: String = "",
    val pointProgress: Float = 0f,
    val partnerName: String = "THEM",
    val partnerLine: String = "",
    val partnerFocusingOn: String? = null,
    /** While you're both at your desks. */
    val togetherLine: String? = null,
    val scores: List<LaptopScore> = emptyList(),
    val goalLine: String = "",
    val goalProgress: Float = 0f,
    val goalMet: Boolean = false,
    /** The gentle break nudge, when it's switched on and you've been at it a while. */
    val nudge: String? = null,
)

/** Builds the laptop screen from the room, the points ledger and your laptop settings. */
internal fun laptopUi(
    room: FocusRoomData,
    names: CoupleNames,
    awards: List<PointAward>,
    goalHours: Int,
    breakNudge: Boolean,
    now: Instant,
    today: LocalDate,
    time: LocalTime,
    is24Hour: Boolean,
): LaptopUi {
    val me = room.me
    val them = room.partner
    val name = (names.partnerName ?: "them").uppercase(Locale.ROOT)
    val pointsOn = room.rate.rate > 0
    val summary = FocusRules.summary(me, room.myTotals, now, room.rate.rate)
    val next = span(summary.toNextPointMs)
    val todayMine = FocusRules.todayMs(me, room.myTotals, now, today)
    val goalMs = goalHours * HOUR
    val together = FocusRules.togetherSoFarMs(me, room.myTotals, them, now)
    val bothFocusing = me.state == FocusState.Focusing && them.state == FocusState.Focusing
    val stretch = FocusRules.stretchMs(me, now)
    fun focusPoints(toMe: Boolean) = awards.filter { it.toMe == toMe && it.reason == FocusRules.POINTS_REASON }.sumOf { it.amount }
    return LaptopUi(
        clock = clock(time, is24Hour),
        focusingOn = me.focusingOn,
        sessionMs = FocusRules.sessionMs(me, now),
        nextPoint = if (pointsOn) "$next TO YOUR NEXT POINT" else "$next TO YOUR NEXT HOUR",
        pointProgress = FocusRules.pointProgress(summary.toNextPointMs),
        partnerName = name,
        partnerLine = when (them.state) {
            FocusState.Focusing -> "$name IS FOCUSING TOO · ${FocusRules.stopwatch(FocusRules.sessionMs(them, now))}"
            FocusState.OnBreak -> {
                val left = FocusRules.breakLeftMs(them, now) ?: 0
                if (left >= 0) "$name IS ON A BREAK · ${FocusRules.countdown(left)} LEFT" else "$name IS ON A BREAK"
            }
            FocusState.Away -> "$name ISN'T IN THE ROOM"
        },
        partnerFocusingOn = them.focusingOn?.takeIf { them.state != FocusState.Away },
        togetherLine = if (!bothFocusing) {
            null
        } else if (pointsOn) {
            "TOGETHER ${span(together)} · BONUS IN ${span(FocusRules.toNextBonusMs(together))}"
        } else {
            "TOGETHER ${span(together)}"
        },
        scores = listOf(
            LaptopScore("TODAY", FocusRules.hours(todayMine), FocusRules.hours(FocusRules.todayMs(them, room.partnerTotals, now, today))),
            LaptopScore(
                "WEEK",
                FocusRules.hours(FocusRules.weekSoFarMs(me, room.myTotals, now, today)),
                FocusRules.hours(FocusRules.weekSoFarMs(them, room.partnerTotals, now, today)),
            ),
            LaptopScore("POINTS", focusPoints(true).toString(), focusPoints(false).toString()),
        ),
        goalLine = "${if (todayMine >= goalMs) "GOAL MET" else "TODAY'S GOAL"} · ${FocusRules.hours(todayMine)} / $goalHours H",
        goalProgress = (todayMine.toFloat() / goalMs).coerceIn(0f, 1f),
        goalMet = todayMine >= goalMs,
        nudge = if (breakNudge && stretch >= FocusRules.NUDGE_AFTER_MS) "${span(stretch)} WITHOUT A BREAK · MAYBE STRETCH" else null,
    )
}

private const val HOUR = 3_600_000L

/** "36 MIN", "1 H 10 MIN", "1 MIN" (never "under a minute": it's counting down to something). */
private fun span(ms: Long): String = FocusRules.duration(ms.coerceAtLeast(60_000)).uppercase(Locale.ROOT)

private fun clock(time: LocalTime, is24Hour: Boolean): String = if (is24Hour) {
    String.format(Locale.ROOT, "%02d:%02d", time.hour, time.minute)
} else {
    val h = (time.hour % 12).let { if (it == 0) 12 else it }
    String.format(Locale.ROOT, "%d:%02d %s", h, time.minute, if (time.hour < 12) "AM" else "PM")
}
