package com.choomhub.app.feature.world

import kotlinx.coroutines.flow.combine
import com.choomhub.app.data.place.FoundPlace
import com.choomhub.app.domain.model.MeetupPlace
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.choomhub.app.core.common.SecondTicker
import com.choomhub.app.data.place.PlaceFinder
import com.choomhub.app.data.snap.SnapImages
import com.choomhub.app.domain.model.CoupleNames
import com.choomhub.app.domain.model.FoodEdit
import com.choomhub.app.domain.model.FoodStop
import com.choomhub.app.domain.model.MeetupActivity
import com.choomhub.app.domain.model.MeetupEdit
import com.choomhub.app.domain.model.MeetupLog
import com.choomhub.app.domain.model.MeetupRules
import com.choomhub.app.domain.model.PushEvent
import com.choomhub.app.domain.model.ShelfSong
import com.choomhub.app.domain.repository.MeetupLogRepository
import com.choomhub.app.domain.repository.Notifier
import com.choomhub.app.domain.repository.ProfileRepository
import com.choomhub.app.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Everything in Our World besides Memory Lane: the cabinet, the sky, the shelf and the map. */
@HiltViewModel
class WorldViewModel @Inject constructor(
    private val meetups: MeetupLogRepository,
    private val placeFinder: PlaceFinder,
    songs: SongRepository,
    profile: ProfileRepository,
    ticker: SecondTicker,
    private val notifier: Notifier,
    private val clock: Clock,
) : ViewModel() {
    val logs: StateFlow<List<MeetupLog>?> = meetups.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val shelf: StateFlow<List<ShelfSong>?> = songs.observeShelf().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val names: StateFlow<CoupleNames> = profile.observeNames().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoupleNames(null, null))

    /** For the live meetup's clock. */
    val now: StateFlow<Instant> = ticker.ticks().onStart { emit(clock.instant()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), clock.instant())

    fun today(): LocalDate = LocalDate.now(clock)

    /** Starts logging one that's happening now; [then] gets its id. */
    fun startLive(then: (String) -> Unit) {
        viewModelScope.launch {
            val id = meetups.startLive() ?: return@launch
            notifier.notifyPartner(PushEvent.MeetupLog, kind = "started")
            then(id)
        }
    }

    fun logPast(date: LocalDate, then: (String) -> Unit) {
        viewModelScope.launch { meetups.logPast(date)?.let(then) }
    }

    fun photo(meetupId: String, photoId: String): Flow<ByteArray?> = meetups.observePhoto(meetupId, photoId)

    /** The full address at a pin, for a Google search of a place logged before addresses were kept. */
    suspend fun addressOf(lat: Double, lon: Double): String? = placeFinder.addressOf(lat, lon)

    /** A Google search for the place a pasted Maps link is to. */
    suspend fun searchFor(link: String): String = placeFinder.searchFor(link)
}

@Serializable
data class MeetupRoute(val id: String)

/** One meetup, being logged or edited. Text fields save themselves a moment after you stop typing. */
@HiltViewModel
class MeetupViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val meetups: MeetupLogRepository,
    private val images: SnapImages,
    private val placesFinder: PlaceFinder,
    private val notifier: Notifier,
    profile: ProfileRepository,
    ticker: SecondTicker,
    private val clock: Clock,
) : ViewModel() {
    val id: String = savedState.toRoute<MeetupRoute>().id

    val names: StateFlow<CoupleNames> = profile.observeNames().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoupleNames(null, null))

    val meetup: StateFlow<MeetupLog?> = meetups.observe(id).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val now: StateFlow<Instant> = ticker.ticks().onStart { emit(clock.instant()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), clock.instant())

    private val _busy = MutableStateFlow<String?>(null)
    /** What's happening right now ("Adding photos…", "Finding you…"), or null. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() = _message.update { null }

    fun photo(photoId: String): Flow<ByteArray?> = meetups.observePhoto(id, photoId)

    private val pending = HashMap<String, Job>()
    private val unsaved = HashMap<String, suspend () -> Unit>()

    /** Saves after a short pause, so typing doesn't write on every key. */
    private fun later(key: String, edit: MeetupEdit, then: () -> Unit = {}) = laterDo(key, { meetups.edit(id, edit) }, then)

    private fun laterDo(key: String, write: suspend () -> Unit, then: () -> Unit = {}) {
        pending.remove(key)?.cancel()
        unsaved[key] = write
        pending[key] = viewModelScope.launch {
            delay(700)
            unsaved.remove(key)
            write()
            then()
        }
    }

    override fun onCleared() {
        // Left the screen mid-typing: what was typed still gets saved.
        val left = unsaved.values.toList()
        unsaved.clear()
        if (left.isNotEmpty()) Flush.scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { left.forEach { it() } }
    }

    private fun now(edit: MeetupEdit) {
        viewModelScope.launch { meetups.edit(id, edit) }
    }

    fun setDate(date: LocalDate) = now(MeetupEdit(date = date))

    fun setMinutes(minutes: Int?) = if (minutes == null) now(MeetupEdit(clear = setOf("minutes"))) else now(MeetupEdit(minutes = minutes.coerceIn(0, MeetupRules.MAX_MINUTES)))

    /** Hours and minutes as they're typed: saved after a pause, no button needed. */
    fun typeMinutes(minutes: Int?) = later("minutes", if (minutes == null) MeetupEdit(clear = setOf("minutes")) else MeetupEdit(minutes = minutes.coerceIn(0, MeetupRules.MAX_MINUTES)))

    fun stopLive() {
        val m = meetup.value ?: return
        viewModelScope.launch { meetups.stopLive(m) }
    }

    // --- Places: a working list, so quick edits to two of them don't undo each other ---

    private val draft = MutableStateFlow<List<MeetupPlace>?>(null)

    /** The places as the screen shows them: what's saved, plus edits still on their way. */
    val places: StateFlow<List<MeetupPlace>> = combine(meetup, draft) { m, d -> d ?: m?.places.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun changePlaces(typing: Boolean = false, block: (MutableList<MeetupPlace>) -> Unit) {
        val next = places.value.toMutableList().also(block)
        draft.value = next
        val edit = MeetupEdit(places = next)
        // The working copy goes once the saved list has caught up with it, not before: showing
        // the older saved list for a moment would undo letters just typed.
        val done: suspend () -> Unit = {
            if (next.none { it.isBlank }) {
                val saved = MeetupRules.cleanPlaces(next)
                kotlinx.coroutines.withTimeoutOrNull(3_000) { meetup.first { it?.places == saved } }
                if (draft.value == next) draft.value = null
            }
        }
        if (typing) {
            later("places", edit) { viewModelScope.launch { done() } }
        } else {
            pending.remove("places")?.cancel()
            unsaved.remove("places")
            viewModelScope.launch {
                meetups.edit(id, edit)
                done()
            }
        }
    }

    /** A new, empty place at the end (kept on screen; saved once it has a name or a pin). */
    fun addPlace() {
        if (places.value.size >= MeetupRules.MAX_PLACES) return
        draft.value = places.value + MeetupPlace("")
    }

    fun removePlace(index: Int) = changePlaces { if (index in it.indices) it.removeAt(index) }

    /** Room for [index] (the screen always shows at least one place, even before it's saved). */
    private fun MutableList<MeetupPlace>.reach(index: Int): Boolean {
        if (index < 0 || index >= MeetupRules.MAX_PLACES) return false
        while (size <= index) add(MeetupPlace(""))
        return true
    }

    /** Typing a name: the pin it had stays until it's found again or moved. */
    fun setPlaceName(index: Int, text: String) = changePlaces(typing = true) { if (it.reach(index)) it[index] = it[index].copy(name = text.take(MeetupRules.MAX_PLACE)) }

    /**
     * Puts place [index] on the map (a new spot: any link it had goes, unless [link] is the new
     * one). The name you typed stays as it is; [name] only fills it in when it's empty.
     */
    private fun pin(index: Int, lat: Double?, lon: Double?, name: String? = null, address: String? = null, link: String? = null) = changePlaces {
        if (it.reach(index)) {
            val old = it[index]
            it[index] = old.copy(
                lat = lat ?: old.lat.takeIf { link != null },
                lon = lon ?: old.lon.takeIf { link != null },
                name = old.name.ifBlank { name.orEmpty() }.take(MeetupRules.MAX_PLACE),
                address = address ?: old.address.takeIf { lat == null && link != null },
                link = link,
            )
        }
    }

    /** Marks place [index] as the one the postcard shows (only one is). */
    fun setCover(index: Int) = changePlaces { list ->
        if (index in list.indices) list.indices.forEach { i -> list[i] = list[i].copy(cover = i == index) }
    }

    /** Dragged place [from] to [to]: the route follows the new order. */
    fun movePlace(from: Int, to: Int) {
        val next = MeetupRules.moved(places.value, from, to)
        if (next != places.value) changePlaces { list -> list.clear(); list.addAll(next) }
    }

    /** What a search found: which one it was. [foodId] when it's for an outlet, else place [index]. */
    data class PlaceChoices(val index: Int, val typed: String, val options: List<FoundPlace>, val foodId: String? = null)

    // --- Finding a place or an outlet on the map: a search, or a pasted Google Maps link ---

    /** The find pop-up, open for place [index] or outlet [foodId], starting from [initial]. */
    data class Finding(val index: Int, val foodId: String?, val initial: String)

    private val _finding = MutableStateFlow<Finding?>(null)
    val finding: StateFlow<Finding?> = _finding.asStateFlow()

    private val _findError = MutableStateFlow<String?>(null)
    val findError: StateFlow<String?> = _findError.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    fun openFind(index: Int) {
        _findError.value = null
        _finding.value = Finding(index, null, places.value.getOrNull(index)?.name.orEmpty())
    }

    fun openFindFood(foodId: String, typed: String) {
        _findError.value = null
        _finding.value = Finding(-1, foodId, typed)
    }

    fun closeFind() {
        _finding.value = null
        _findError.value = null
    }

    /**
     * Looks up what's typed in the pop-up (not the name: that's only for showing) and asks which
     * of the matches it was.
     */
    fun search(query: String) {
        val f = _finding.value ?: return
        val text = query.trim()
        if (text.isBlank()) {
            _findError.value = "Type what to look for."
            return
        }
        viewModelScope.launch {
            _searching.value = true
            _findError.value = null
            val hits = placesFinder.searchAll(text, nearToday(f.foodId))
            _searching.value = false
            if (_finding.value != f) return@launch
            if (hits.isEmpty()) {
                _findError.value = "Nothing found for \u201c$text\u201d. Try other words, or paste its Google Maps link."
            } else {
                _finding.value = null
                _choices.value = PlaceChoices(f.index, text, hits, f.foodId)
            }
        }
    }

    /**
     * Uses a pasted Google Maps link: tapping the place later opens that exact place, and its spot
     * goes on the map when the link carries one.
     */
    fun useLink(text: String) {
        val f = _finding.value ?: return
        viewModelScope.launch {
            _searching.value = true
            _findError.value = null
            val linked = placesFinder.readLink(text)
            _searching.value = false
            if (_finding.value != f) return@launch
            if (linked == null) {
                _findError.value = "That isn't a Google Maps link. In Maps, open the place, tap Share, and copy the link."
                return@launch
            }
            _finding.value = null
            if (f.foodId != null) {
                later(
                    f.foodId,
                    FoodEdit(
                        name = linked.name?.takeIf { foodNameBlank(f.foodId) },
                        address = linked.address,
                        lat = linked.lat,
                        lon = linked.lon,
                        link = linked.link,
                    ),
                    now = true,
                )
            } else {
                pin(f.index, linked.lat, linked.lon, linked.name, linked.address, linked.link)
            }
            if (!linked.hasPin) _message.value = "Link saved: tapping the place searches for it. It didn't say where on the map, so pin it yourself for the atlas."
        }
    }

    /** Searches start near where you already were that day. */
    private fun nearToday(skipFood: String? = null): Pair<Double, Double>? {
        val placesPin = places.value.firstOrNull { it.hasPin }?.let { it.lat!! to it.lon!! }
        return placesPin ?: foods.value.firstOrNull { it.id != skipFood && it.hasPin }?.let { it.lat!! to it.lon!! }
    }

    private val _choices = MutableStateFlow<PlaceChoices?>(null)
    val choices: StateFlow<PlaceChoices?> = _choices.asStateFlow()

    /**
     * Picked from the search: its spot and address. The name you gave it stays (the match's own
     * name only fills an empty one).
     */
    fun choose(option: FoundPlace?) {
        val c = _choices.value ?: return
        _choices.value = null
        if (option == null) return
        if (c.foodId != null) {
            later(c.foodId, FoodEdit(name = (option.name ?: c.typed).takeIf { foodNameBlank(c.foodId) }, address = option.address ?: "", lat = option.lat, lon = option.lon, clear = setOf("link")), now = true)
        } else {
            pin(c.index, option.lat, option.lon, option.name, option.address)
        }
    }

    val canFindHere: Boolean get() = placesFinder.hasLocationPermission()

    /** Pins place [index] where this phone is now, and names it if it has no name. */
    fun useHere(index: Int) {
        viewModelScope.launch {
            _busy.value = "Finding where you are…"
            val here = placesFinder.here()
            _busy.value = null
            if (here == null) {
                _message.value = "Couldn't get your location. Turn on location, or pin it yourself."
            } else {
                pin(index, here.lat, here.lon, here.name, placesFinder.addressOf(here.lat, here.lon))
            }
        }
    }

    /** A pin dropped on the map by hand; names it if it has no name yet. */
    fun pinAt(index: Int, lat: Double, lon: Double) {
        viewModelScope.launch {
            val name = if (places.value.getOrNull(index)?.name.isNullOrBlank()) placesFinder.nameOf(lat, lon) else null
            pin(index, lat, lon, name, placesFinder.addressOf(lat, lon))
        }
    }

    // --- Where you ate: outlets, scores, one shared remark, food photos ---

    val foods: StateFlow<List<FoodStop>> = meetups.observeFoods(id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun foodPhoto(foodId: String, photoId: String): Flow<ByteArray?> = meetups.observeFoodPhoto(id, foodId, photoId)

    private fun later(foodId: String, edit: FoodEdit, now: Boolean = false, key: String = "food_$foodId") {
        if (now) {
            pending.remove(key)?.cancel()
            unsaved.remove(key)
            viewModelScope.launch { meetups.editFood(id, foodId, edit) }
        } else {
            laterDo(key, { meetups.editFood(id, foodId, edit) })
        }
    }

    fun addFood() {
        if (foods.value.size >= MeetupRules.MAX_FOODS) return
        viewModelScope.launch { meetups.addFood(id) }
    }

    /** The outlet names as last typed, ahead of their save. */
    private val typedFoodNames = HashMap<String, String>()

    private fun foodNameBlank(foodId: String) = (typedFoodNames[foodId] ?: foods.value.firstOrNull { it.id == foodId }?.name).isNullOrBlank()

    /** Typing the outlet's name: only what it's called here (the spot it was found at stays). */
    fun setFoodName(foodId: String, text: String) {
        typedFoodNames[foodId] = text
        later(foodId, FoodEdit(name = text.take(MeetupRules.MAX_PLACE)), key = "food_name_$foodId")
    }

    fun setRemark(foodId: String, text: String) =
        later(foodId, if (text.isBlank()) FoodEdit(clear = setOf("remark")) else FoodEdit(remark = text.take(MeetupRules.MAX_REMARK)), key = "food_remark_$foodId")

    /** Your score; tapping the same one again takes it back. */
    fun rate(foodId: String, score: Int) {
        val mine = foods.value.firstOrNull { it.id == foodId }?.myScore
        viewModelScope.launch { meetups.rateFood(id, foodId, if (mine == score) null else score) }
    }

    fun removeFood(foodId: String) {
        val food = foods.value.firstOrNull { it.id == foodId } ?: return
        listOf("food_$foodId", "food_name_$foodId", "food_remark_$foodId").forEach { pending.remove(it)?.cancel(); unsaved.remove(it) }
        viewModelScope.launch { meetups.removeFood(id, food) }
    }

    /** Food photos for one outlet (up to four), made small like the date's own, film-stamped when live. */
    fun addFoodPhotos(foodId: String, uris: List<Uri>, fromCamera: Boolean = false) {
        val food = foods.value.firstOrNull { it.id == foodId } ?: return
        val room = MeetupRules.MAX_FOOD_PHOTOS - food.photos.size
        if (room <= 0) {
            _message.value = "Four's the most for one place. Take one out to add another."
            return
        }
        if (uris.size > room) _message.value = "Only $room more fit, so the first $room were added."
        viewModelScope.launch {
            _busy.value = "Adding photos…"
            uris.take(room).forEach { uri ->
                val prepared = images.prepare(uri)
                val current = foods.value.firstOrNull { it.id == foodId } ?: return@forEach
                val live = meetup.value?.live == true
                val stamp = if (fromCamera && live) MeetupRules.stamp(java.time.LocalTime.now(clock)) else null
                if (prepared != null) meetups.addFoodPhoto(id, current, prepared, stamp)
            }
            _busy.value = null
        }
    }

    fun removeFoodPhoto(foodId: String, photoId: String) {
        val food = foods.value.firstOrNull { it.id == foodId } ?: return
        viewModelScope.launch { meetups.removeFoodPhoto(id, food, photoId) }
    }

    fun toggle(activity: MeetupActivity) {
        val did = meetup.value?.did ?: return
        val off = activity in did
        // Unticking Other drops what was written for it too.
        if (off && activity == MeetupActivity.Other) extrasDraft.value = null
        now(MeetupEdit(did = if (off) did - activity else did + activity, extras = if (off && activity == MeetupActivity.Other) emptyList() else null))
    }

    // --- Short lists (firsts, your own activities): a working copy, like the places ---

    private val firstsDraft = MutableStateFlow<List<String>?>(null)
    private val extrasDraft = MutableStateFlow<List<String>?>(null)

    val firsts: StateFlow<List<String>> = combine(meetup, firstsDraft) { m, d -> d ?: m?.firsts.orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val extras: StateFlow<List<String>> = combine(meetup, extrasDraft) { m, d -> d ?: m?.extras.orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun changeLines(
        key: String,
        draft: MutableStateFlow<List<String>?>,
        current: StateFlow<List<String>>,
        edit: (List<String>) -> MeetupEdit,
        typing: Boolean,
        block: (MutableList<String>) -> Unit,
    ) {
        val next = current.value.toMutableList().also(block)
        draft.value = next
        val done: suspend () -> Unit = {
            if (next.none { it.isBlank() }) {
                val saved = next.mapNotNull { MeetupRules.clean(it, 1_000) }
                kotlinx.coroutines.withTimeoutOrNull(3_000) { meetup.first { m -> (if (key == "firsts") m?.firsts else m?.extras) == saved } }
                if (draft.value == next) draft.value = null
            }
        }
        if (typing) {
            later(key, edit(next)) { viewModelScope.launch { done() } }
        } else {
            pending.remove(key)?.cancel()
            unsaved.remove(key)
            viewModelScope.launch { meetups.edit(id, edit(next)); done() }
        }
    }

    private fun MutableList<String>.reachLine(index: Int, max: Int): Boolean {
        if (index < 0 || index >= max) return false
        while (size <= index) add("")
        return true
    }

    fun addFirst() { if (firsts.value.size < MeetupRules.MAX_FIRSTS) firstsDraft.value = firsts.value + "" }

    fun setFirst(index: Int, text: String) = changeLines("firsts", firstsDraft, firsts, { MeetupEdit(firsts = it) }, typing = true) {
        if (it.reachLine(index, MeetupRules.MAX_FIRSTS)) it[index] = text.take(MeetupRules.MAX_FIRST)
    }

    fun removeFirst(index: Int) = changeLines("firsts", firstsDraft, firsts, { MeetupEdit(firsts = it) }, typing = false) { if (index in it.indices) it.removeAt(index) }

    fun addExtra() { if (extras.value.size < MeetupRules.MAX_EXTRAS) extrasDraft.value = extras.value + "" }

    fun setExtra(index: Int, text: String) = changeLines("extras", extrasDraft, extras, { MeetupEdit(extras = it) }, typing = true) {
        if (it.reachLine(index, MeetupRules.MAX_EXTRAS)) it[index] = text.take(MeetupRules.MAX_EXTRA)
    }

    fun removeExtra(index: Int) = changeLines("extras", extrasDraft, extras, { MeetupEdit(extras = it) }, typing = false) { if (index in it.indices) it.removeAt(index) }

    fun setNote(text: String) = later("note", if (text.isBlank()) MeetupEdit(clear = setOf("note")) else MeetupEdit(note = text))

    /** Adds photos (camera or gallery), up to twelve in all, each made small (1080 px) first. */
    /**
     * Adds photos (camera or gallery), up to twelve in all, each made small (1080 px) first. One
     * taken with the camera while the date is live gets the film time stamp.
     */
    fun addPhotos(uris: List<Uri>, fromCamera: Boolean = false) {
        val m = meetup.value ?: return
        val room = MeetupRules.MAX_PHOTOS - m.photos.size
        if (room <= 0) {
            _message.value = "That's twelve already. Take one out to add another."
            return
        }
        if (uris.size > room) _message.value = "Only $room more fit, so the first $room were added."
        viewModelScope.launch {
            _busy.value = "Adding photos…"
            uris.take(room).forEach { uri ->
                val prepared = images.prepare(uri)
                val current = meetup.value ?: return@forEach
                val stamp = if (fromCamera && current.live) MeetupRules.stamp(java.time.LocalTime.now(clock)) else null
                if (prepared != null) meetups.addPhoto(current, prepared, stamp)
            }
            _busy.value = null
        }
    }

    fun removePhoto(photoId: String) {
        val m = meetup.value ?: return
        viewModelScope.launch { meetups.removePhoto(m, photoId) }
    }

    /** Moves a photo earlier (negative) or later; to the very front makes it the thumbnail. */
    fun movePhoto(photoId: String, by: Int) {
        val m = meetup.value ?: return
        val order = MeetupRules.move(m.photoIds, photoId, by)
        if (order != m.photoIds) viewModelScope.launch { meetups.reorder(m, order) }
    }

    fun makeFirst(photoId: String) = movePhoto(photoId, -MeetupRules.MAX_PHOTOS)

    /** The photos in a new order, from dragging them about; the first is the cover. */
    fun reorderTo(order: List<String>) {
        val m = meetup.value ?: return
        if (order != m.photoIds && order.toSet() == m.photoIds.toSet()) viewModelScope.launch { meetups.reorder(m, order) }
    }

    /** Done for now: tells them it's pinned (once). */
    /** Writes whatever was typed and is still waiting for its pause, right now. */
    private suspend fun saveNow() {
        val left = unsaved.values.toList()
        unsaved.keys.toList().forEach { pending.remove(it)?.cancel() }
        unsaved.clear()
        left.forEach { it() }
    }

    fun pinned() {
        // Pinning takes the time (and anything else) as typed, no need to wait or press anything.
        // It outlives the screen, which closes straight after.
        Flush.scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            saveNow()
            val m = meetup.value ?: return@launch
            notifier.notifyPartner(PushEvent.MeetupLog, detail = listOfNotNull(m.place, m.minutes?.let(MeetupRules::duration)).joinToString(" · ").ifEmpty { null }, kind = "logged")
        }
    }

    fun delete(then: () -> Unit) {
        val m = meetup.value ?: return
        viewModelScope.launch {
            meetups.delete(m)
            then()
        }
    }
}

/** Outlives a screen, for saving what was typed just before leaving it. */
private object Flush {
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
}
