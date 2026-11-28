package com.choomhub.app.domain.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** What you did, ticked on a meetup. */
enum class MeetupActivity(val wire: String, val label: String) {
    Food("food", "Food"),
    Walk("walk", "Walk"),
    JustTalked("talked", "Just talked"),
    Cigs("cigs", "Cigs"),
    Drinks("drinks", "Drinks"),
    Movie("movie", "Movie"),
    Other("other", "Other"),
    ;

    companion object {
        fun fromWire(wire: String): MeetupActivity? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * Somewhere you went that day: the name you gave it (only for showing), its spot on the map if it
 * has one, the address it was found at, a Google Maps link if you pasted one (tapping it opens
 * that exact place), and whether it's the one the postcard shows.
 */
data class MeetupPlace(
    val name: String,
    val lat: Double? = null,
    val lon: Double? = null,
    val address: String? = null,
    val link: String? = null,
    val cover: Boolean = false,
) {
    val hasPin: Boolean get() = lat != null && lon != null

    /** Typed nothing and pinned nothing: not worth keeping. */
    val isBlank: Boolean get() = name.isBlank() && !hasPin && link == null
}

/** A photo in a meetup: [thumb] is small, for lists; the full picture loads separately. */
data class MeetupPhoto(val id: String, val thumb: ByteArray?) {
    override fun equals(other: Any?): Boolean = other is MeetupPhoto && other.id == id && (thumb?.size ?: 0) == (other.thumb?.size ?: 0)
    override fun hashCode(): Int = id.hashCode()
}

/**
 * One time you met, as pinned in the specimen cabinet. Only [date] is required; everything
 * else can be filled in later, by either of you. While [live], the time together is still counting
 * from [startedAt].
 */
data class MeetupLog(
    val id: String,
    val date: LocalDate,
    val minutes: Int? = null,
    val live: Boolean = false,
    val startedAt: Instant? = null,
    /** Where you went, in the order you went (or added them). The first is the one previews show. */
    val places: List<MeetupPlace> = emptyList(),
    val note: String? = null,
    val did: Set<MeetupActivity> = emptySet(),
    /** What you did that isn't on the list, in your words (with "Other" ticked). */
    val extras: List<String> = emptyList(),
    /** Firsts: things you did together for the first time that day. */
    val firsts: List<String> = emptyList(),
    /** In order: the first one is the thumbnail. */
    val photos: List<MeetupPhoto> = emptyList(),
    /** Photos taken with the camera while the date was live: photo id -> the time, "21:43". */
    val stamps: Map<String, String> = emptyMap(),
    val byMe: Boolean = false,
    val createdAt: Instant? = null,
) {
    /** Time together: still counting while live. */
    fun minutesAt(now: Instant): Int? = if (live && startedAt != null) {
        Duration.between(startedAt, now).toMinutes().toInt().coerceIn(0, MeetupRules.MAX_MINUTES)
    } else {
        minutes
    }

    /** The place the postcard shows: the one marked for it, else the first. */
    val place: String? get() = (places.firstOrNull { it.cover && it.name.isNotBlank() } ?: places.firstOrNull { it.name.isNotBlank() })?.name

    /** The places that are on the map, in order. */
    val pins: List<MeetupPlace> get() = places.filter { it.hasPin }

    val hasPin: Boolean get() = pins.isNotEmpty()

    val photoIds: List<String> get() = photos.map { it.id }

    /** A small picture of the first photo, for lists, the sky and the map. */
    val thumb: ByteArray? get() = photos.firstOrNull()?.thumb

    override fun equals(other: Any?): Boolean = other is MeetupLog && other.id == id && other.date == date && other.minutes == minutes &&
        other.live == live && other.startedAt == startedAt && other.places == places &&
        other.note == note && other.did == did && other.extras == extras && other.firsts == firsts && other.photos == photos && other.stamps == stamps

    override fun hashCode(): Int = id.hashCode()
}

/**
 * Somewhere you ate on a date: the outlet, where it is if it was found, what you each gave it out
 * of ten, one remark you share, and photos of the food. Separate from the "Food" tag.
 */
data class FoodStop(
    val id: String,
    val name: String,
    val address: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val remark: String? = null,
    /** A Google Maps link to the outlet, if you pasted one: tapping it opens that exact place. */
    val link: String? = null,
    /** Your score out of ten, or null if you haven't scored it. */
    val myScore: Int? = null,
    /** Their score out of ten, or null. */
    val theirScore: Int? = null,
    val photos: List<MeetupPhoto> = emptyList(),
    /** Food photos taken with the camera while the date was live: photo id -> "21:43". */
    val stamps: Map<String, String> = emptyMap(),
    val createdAt: Instant? = null,
) {
    val hasPin: Boolean get() = lat != null && lon != null

    /** Worth showing on the date page: it has a name. */
    val shown: Boolean get() = name.isNotBlank()

    /** The two scores together: "8.5", "8", or null before either of you scores it. */
    val average: String? get() = MeetupRules.average(listOfNotNull(myScore, theirScore))

    val photoIds: List<String> get() = photos.map { it.id }
}

/** A change to an outlet (null fields stay; [clear] lists ones to empty: "address", "remark", "link", "pin"). */
data class FoodEdit(
    val name: String? = null,
    val address: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val remark: String? = null,
    val link: String? = null,
    val clear: Set<String> = emptySet(),
)

/** A change to a meetup's details (null fields stay as they are; [clear] lists the ones to empty). */
data class MeetupEdit(
    val date: LocalDate? = null,
    val minutes: Int? = null,
    /** The whole list, replaced (blank entries are dropped). */
    val places: List<MeetupPlace>? = null,
    val note: String? = null,
    val did: Set<MeetupActivity>? = null,
    /** The whole list, replaced (blanks dropped). */
    val extras: List<String>? = null,
    /** The whole list, replaced (blanks dropped). */
    val firsts: List<String>? = null,
    val clear: Set<String> = emptySet(),
)

object MeetupRules {
    const val MAX_PHOTOS = 12
    const val MAX_PLACE = 80
    const val MAX_PLACES = 6
    const val MAX_NOTE = 500
    const val MAX_FIRST = 80
    const val MAX_FIRSTS = 6
    const val MAX_EXTRA = 40
    const val MAX_EXTRAS = 5
    const val MAX_ADDRESS = 160
    const val MAX_FOODS = 6
    const val MAX_FOOD_PHOTOS = 4
    const val MAX_REMARK = 200
    const val MAX_LINK = 1000

    /** A pasted link worth keeping: https only, and not too long. */
    fun cleanLink(link: String?): String? = link?.trim()?.takeIf { it.startsWith("https://") && it.length <= MAX_LINK && it.none(Char::isWhitespace) }

    /** Scores out of ten, averaged: "8.5", "8" (no ".0"), or null with none. */
    fun average(scores: List<Int>): String? {
        if (scores.isEmpty()) return null
        val tenths = Math.round(scores.sum() * 10.0 / scores.size).toInt()
        return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    }

    /** Moves the item at [from] to [to] (both clamped); for dragging places into order. */
    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices) return list
        val j = to.coerceIn(0, list.lastIndex)
        if (from == j) return list
        return list.toMutableList().apply { add(j, removeAt(from)) }
    }

    /** Lines worth keeping: tidied, blanks dropped, each at most [max] long, at most [count] of them. */
    fun cleanLines(lines: List<String>, max: Int, count: Int): List<String> = lines.mapNotNull { clean(it, max) }.take(count)

    /** What a live photo's film stamp says: the time it was taken, "21:43". */
    fun stamp(at: java.time.LocalTime): String = "%02d:%02d".format(at.hour, at.minute)
    const val MAX_MINUTES = 24 * 60

    fun clean(text: String?, max: Int): String? = text?.replace(Regex("[\\t ]+"), " ")?.trim()?.take(max)?.ifEmpty { null }

    /** "5h 40m", "45m", "6h". */
    fun duration(minutes: Int): String = when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }

    /** Moves photo [id] by [by] places (clamped); moving it to the front makes it the thumbnail. */
    fun move(order: List<String>, id: String, by: Int): List<String> {
        val i = order.indexOf(id)
        if (i < 0) return order
        val j = (i + by).coerceIn(0, order.lastIndex)
        if (i == j) return order
        return order.toMutableList().apply { removeAt(i); add(j, id) }
    }

    /** Places within about 300 m of each other count as one pin. */
    fun samePlace(a: MeetupPlace, b: MeetupPlace): Boolean {
        if (!a.hasPin || !b.hasPin) return false
        return kotlin.math.abs(a.lat!! - b.lat!!) < 0.003 && kotlin.math.abs(a.lon!! - b.lon!!) < 0.003
    }

    /** The places worth saving: trimmed, blanks dropped, at most [MAX_PLACES]. */
    fun cleanPlaces(places: List<MeetupPlace>): List<MeetupPlace> {
        val kept = places
            .map { it.copy(name = clean(it.name, MAX_PLACE).orEmpty(), address = clean(it.address, MAX_ADDRESS), link = cleanLink(it.link)) }
            .filterNot { it.isBlank }
            .take(MAX_PLACES)
        // Only one shows on the postcard.
        val cover = kept.indexOfFirst { it.cover }
        return kept.mapIndexed { i, p -> if (p.cover && i != cover) p.copy(cover = false) else p }
    }

    /** Meetups in date order (oldest first), for the sky. */
    fun inOrder(all: List<MeetupLog>): List<MeetupLog> = all.sortedWith(compareBy<MeetupLog> { it.date }.thenBy { it.createdAt })
}
