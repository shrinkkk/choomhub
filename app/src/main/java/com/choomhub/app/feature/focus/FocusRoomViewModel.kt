package com.choomhub.app.feature.focus

import android.content.Context
import android.text.format.DateFormat
import androidx.core.content.edit
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.choomhub.app.core.common.SecondTicker
import com.choomhub.app.domain.model.CatActivity
import com.choomhub.app.domain.model.CatOuting
import com.choomhub.app.domain.model.CatRules
import com.choomhub.app.domain.model.SessionSummary
import com.choomhub.app.domain.model.CoupleNames
import com.choomhub.app.domain.model.FocusRoomData
import com.choomhub.app.domain.model.FocusRules
import com.choomhub.app.domain.model.FocusSession
import com.choomhub.app.domain.model.FocusState
import com.choomhub.app.domain.model.FocusTotals
import com.choomhub.app.domain.model.JamLink
import com.choomhub.app.domain.model.PointsRole
import com.choomhub.app.domain.model.PushEvent
import com.choomhub.app.domain.repository.FocusRepository
import com.choomhub.app.domain.repository.Notifier
import com.choomhub.app.domain.repository.PointsRepository
import com.choomhub.app.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** What the focus room screen shows. */
data class FocusRoomUi(
    val loaded: Boolean = false,
    val scene: RoomScene = RoomScene(blank("You"), blank("Them"), together = false),
    val me: FocusSession = FocusSession(),
    val partner: FocusSession = FocusSession(),
    val partnerName: String = "them",
    /** Time left on your break (negative once it's over); null when you're not on one. */
    val myBreakLeftMs: Long? = null,
    val jam: JamLink? = null,
    /** What leaving now would come to (for the "leave?" pop-up). */
    val summary: SessionSummary? = null,
    val laptop: LaptopUi = LaptopUi(),
) {
    val partnerInRoom: Boolean get() = partner.state != FocusState.Away
}

private fun blank(name: String) = RoomPerson(name, Spot.Away, "--:--", weekHours = "0.0", totalHours = "0.0")

/** Builds the room picture from the stored sessions. [iAmHim]: you have the left desk. */
internal fun roomScene(room: FocusRoomData, names: CoupleNames, now: Instant, today: LocalDate): RoomScene {
    val iAmHim = names.myRole != PointsRole.GoodGirl
    val mine = person(names.myName ?: "You", room.me, room.myTotals, now, today)
    val theirs = person(names.partnerName ?: "Them", room.partner, room.partnerTotals, now, today)
    return RoomScene(
        him = if (iAmHim) mine else theirs,
        her = if (iAmHim) theirs else mine,
        together = room.me.state == FocusState.Focusing && room.partner.state == FocusState.Focusing,
        jam = room.jam != null,
        catOuting = room.cat,
        myDeskLeft = iAmHim.takeIf { room.me.state == FocusState.Focusing },
    )
}

private fun person(name: String, s: FocusSession, totals: FocusTotals, now: Instant, today: LocalDate): RoomPerson {
    val left = FocusRules.breakLeftMs(s, now)
    val week = totals.weekMsAt(today)
    return RoomPerson(
        name = name,
        spot = when (s.state) {
            FocusState.Focusing -> Spot.Desk
            FocusState.OnBreak -> Spot.Beanbag
            FocusState.Away -> Spot.Away
        },
        tvTime = when (s.state) {
            FocusState.Focusing -> FocusRules.stopwatch(FocusRules.sessionMs(s, now))
            FocusState.OnBreak -> FocusRules.countdown(left ?: 0)
            FocusState.Away -> "--:--"
        },
        tvOverrun = left != null && left < 0,
        weekHours = FocusRules.hours(week),
        totalHours = FocusRules.hours(totals.totalMs),
        weekMinutes = week / 60_000,
    )
}

@HiltViewModel
class FocusRoomViewModel @Inject constructor(
    private val repository: FocusRepository,
    profileRepository: ProfileRepository,
    pointsRepository: PointsRepository,
    ticker: SecondTicker,
    private val controller: FocusController,
    private val notifier: Notifier,
    private val sound: AmbientSound,
    private val prefs: FocusPrefs,
    private val dnd: DoNotDisturb,
    private val clock: Clock,
    @ApplicationContext private val context: Context,
    private val saved: SavedStateHandle,
) : ViewModel() {

    private val laptopSettings = combine(prefs.goalHours, prefs.breakNudge) { goal, nudge -> goal to nudge }

    val state: StateFlow<FocusRoomUi> = combine(
        repository.observeRoom(),
        profileRepository.observeNames(),
        pointsRepository.observeAwards().onStart { emit(emptyList()) },
        laptopSettings,
        ticker.ticks().onStart { emit(clock.instant()) },
    ) { room, names, awards, (goal, nudge), now ->
        val local = now.atZone(clock.zone)
        FocusRoomUi(
            loaded = true,
            scene = roomScene(room, names, now, LocalDate.now(clock)),
            me = room.me,
            partner = room.partner,
            partnerName = names.partnerName ?: "them",
            myBreakLeftMs = FocusRules.breakLeftMs(room.me, now),
            jam = room.jam,
            summary = FocusRules.summary(room.me, room.myTotals, now, room.rate.rate),
            laptop = laptopUi(room, names, awards, goal, nudge, now, local.toLocalDate(), local.toLocalTime(), DateFormat.is24HourFormat(context)),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusRoomUi())

    val soundKind: StateFlow<AmbientKind?> = sound.kind
    val volume: StateFlow<Float> = sound.volume

    val goalHours: StateFlow<Int> = prefs.goalHours
    val breakNudge: StateFlow<Boolean> = prefs.breakNudge
    val laptopOnSit: StateFlow<Boolean> = prefs.laptopOnSit
    val autoDim: StateFlow<Boolean> = prefs.autoDim

    private val _laptopOpen = MutableStateFlow(false)

    /** Whether you've opened your laptop (the quiet screen); only while you're at your desk. */
    val laptopOpen: StateFlow<Boolean> = _laptopOpen

    /** You took a break from the laptop: it opens again when you're back at your desk. */
    private var backToLaptop = false

    private val _dndAllowed = MutableStateFlow(dnd.isAllowed)
    val dndAllowed: StateFlow<Boolean> = _dndAllowed

    private val roomPrefs get() = context.getSharedPreferences("focus_room", Context.MODE_PRIVATE)

    /** Ask about Do Not Disturb once, the first time you come in without it allowed. */
    val askAboutDnd = MutableStateFlow(!dnd.isAllowed && !roomPrefs.getBoolean(KEY_ASKED_DND, false))

    /** The break end you've already dealt with in the app (so its pop-up doesn't come back). */
    val dismissedBreakEnd = MutableStateFlow<Instant?>(null)

    /** Leaving from here (rather than from the notification). */
    private var leaving = false

    private val _leftElsewhere = MutableStateFlow(false)

    /** You left from the notification while the room was open: the screen closes too. */
    val leftElsewhere: StateFlow<Boolean> = _leftElsewhere

    init {
        // Coming in: start focusing (unless you're already in, e.g. back from a break). If this
        // screen is only being restored (the app was closed in the background) after you left
        // from the notification, it closes instead of sitting you back down.
        viewModelScope.launch {
            val me = repository.observeRoom().first().me
            when {
                me.state != FocusState.Away -> controller.sync(me)
                saved.get<Boolean>(KEY_CAME_IN) == true -> _leftElsewhere.value = true
                else -> controller.enter()
            }
            saved[KEY_CAME_IN] = true
        }
        // The laptop shuts when you get up, and opens as you sit down if you asked it to (or
        // after a break you took from it).
        viewModelScope.launch {
            var last: FocusState? = null
            repository.observeRoom().map { it.me.state }.distinctUntilChanged().collect { now ->
                if (now == FocusState.Away && last != null && last != FocusState.Away && !leaving) _leftElsewhere.value = true
                when {
                    now != FocusState.Focusing -> _laptopOpen.value = false
                    last == FocusState.OnBreak && backToLaptop -> _laptopOpen.value = true
                    last != FocusState.Focusing && prefs.laptopOnSit.value -> _laptopOpen.value = true
                }
                if (now == FocusState.Focusing) backToLaptop = false
                last = now
            }
        }
    }

    fun openLaptop() {
        if (state.value.me.state == FocusState.Focusing) _laptopOpen.value = true
    }

    fun closeLaptop() {
        _laptopOpen.value = false
    }

    fun dndAsked() {
        askAboutDnd.value = false
        roomPrefs.edit { putBoolean(KEY_ASKED_DND, true) }
    }

    fun dndSettingsIntent() = dnd.settingsIntent()

    /** Back from Android's settings (or the app coming back): apply Do Not Disturb if it's now allowed. */
    fun onResume() {
        _dndAllowed.value = dnd.isAllowed
        viewModelScope.launch { controller.sync() }
        sound.start()
    }

    fun onPause() = sound.stop()

    /** Picks a sound (null: silence); it plays straight away, since the room is on screen. */
    fun chooseSound(kind: AmbientKind?) = sound.choose(kind, play = true)

    fun setVolume(v: Float) = sound.setVolume(v)

    fun setGoalHours(hours: Int) = prefs.setGoalHours(hours)

    fun setBreakNudge(on: Boolean) = prefs.setBreakNudge(on)

    fun setLaptopOnSit(on: Boolean) = prefs.setLaptopOnSit(on)

    fun setAutoDim(on: Boolean) = prefs.setAutoDim(on)

    fun setFocusingOn(text: String) = viewModelScope.launch { controller.setFocusingOn(text) }

    fun takeBreak(minutes: Int) {
        backToLaptop = _laptopOpen.value
        _laptopOpen.value = false
        viewModelScope.launch { controller.startBreak(minutes) }
    }

    fun extendBreak(minutes: Int) {
        dismissedBreakEnd.value = null
        viewModelScope.launch { controller.extendBreak(minutes) }
    }

    fun backToFocus() = viewModelScope.launch { controller.resume() }

    fun dismissBreakOver() {
        dismissedBreakEnd.value = state.value.me.breakEndsAt
    }

    fun leave(then: () -> Unit) = viewModelScope.launch {
        leaving = true
        sound.stop()
        controller.leave()
        then()
    }

    fun nudge() = viewModelScope.launch { controller.nudge() }

    /** Tapping the sleeping cat sends it off for a minute: to the fish, the post, the guitar or the window. */
    fun sendCat() {
        val scene = state.value.scene
        val now = clock.instant()
        if (catSpot(scene, now.toEpochMilli()) != CatSpot.Bed || CatRules.isOut(scene.catOuting, now.toEpochMilli())) return
        viewModelScope.launch { repository.sendCat(CatOuting(CatActivity.entries.random(), now)) }
    }

    fun setJam(input: String): Boolean {
        val url = FocusRules.cleanJamUrl(input) ?: return false
        viewModelScope.launch {
            repository.setJam(url)
            notifier.notifyPartner(PushEvent.JamLeft)
        }
        return true
    }

    fun clearJam() = viewModelScope.launch { repository.setJam(null) }

    override fun onCleared() {
        sound.stop()
    }

    private companion object {
        const val KEY_ASKED_DND = "dnd_asked"
        const val KEY_CAME_IN = "came_in"
    }
}
