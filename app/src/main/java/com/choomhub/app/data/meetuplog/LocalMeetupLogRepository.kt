package com.choomhub.app.data.meetuplog

import com.choomhub.app.domain.model.FoodEdit
import com.choomhub.app.domain.model.FoodStop
import com.choomhub.app.domain.model.MeetupEdit
import com.choomhub.app.domain.model.MeetupLog
import com.choomhub.app.domain.model.MeetupPhoto
import com.choomhub.app.domain.model.MeetupRules
import com.choomhub.app.domain.model.PreparedSnap
import com.choomhub.app.domain.repository.MeetupLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Without Firebase (and in tests): the cabinet lives in memory on this phone. */
@Singleton
open class LocalMeetupLogRepository @Inject constructor(private val clock: Clock) : MeetupLogRepository {
    val meetups = MutableStateFlow<List<MeetupLog>>(emptyList())
    private val pictures = HashMap<String, ByteArray>()
    private var next = 1

    override fun observe(): Flow<List<MeetupLog>> = meetups.map { list -> list.sortedWith(compareByDescending<MeetupLog> { it.date }.thenByDescending { it.createdAt }) }
    override fun observe(id: String): Flow<MeetupLog?> = meetups.map { list -> list.firstOrNull { it.id == id } }
    override fun observePhoto(meetupId: String, photoId: String): Flow<ByteArray?> = meetups.map { pictures[photoId] }

    private fun add(m: MeetupLog): String {
        meetups.update { it + m }
        return m.id
    }

    private fun change(id: String, block: (MeetupLog) -> MeetupLog) = meetups.update { list -> list.map { if (it.id == id) block(it) else it } }

    override suspend fun startLive(): String = add(MeetupLog("m${next++}", LocalDate.now(clock), live = true, startedAt = clock.instant(), byMe = true, createdAt = clock.instant()))

    override suspend fun logPast(date: LocalDate): String = add(MeetupLog("m${next++}", date, byMe = true, createdAt = clock.instant()))

    override suspend fun stopLive(meetup: MeetupLog) = change(meetup.id) { it.copy(live = false, minutes = it.minutesAt(clock.instant()) ?: 0) }

    override suspend fun edit(meetupId: String, edit: MeetupEdit) = change(meetupId) { m ->
        var r = m.copy(
            date = edit.date ?: m.date,
            minutes = edit.minutes?.coerceIn(0, MeetupRules.MAX_MINUTES) ?: m.minutes,
            live = if (edit.minutes != null) false else m.live,
            places = edit.places?.let(MeetupRules::cleanPlaces) ?: m.places,
            note = edit.note?.let { MeetupRules.clean(it, MeetupRules.MAX_NOTE) } ?: m.note,
            did = edit.did ?: m.did,
            extras = edit.extras?.let { MeetupRules.cleanLines(it, MeetupRules.MAX_EXTRA, MeetupRules.MAX_EXTRAS) } ?: m.extras,
            firsts = edit.firsts?.let { MeetupRules.cleanLines(it, MeetupRules.MAX_FIRST, MeetupRules.MAX_FIRSTS) } ?: m.firsts,
        )
        edit.clear.forEach { field ->
            r = when (field) {
                "minutes" -> r.copy(minutes = null)
                "places" -> r.copy(places = emptyList())
                "note" -> r.copy(note = null)
                else -> r
            }
        }
        r
    }

    override suspend fun addPhoto(meetup: MeetupLog, photo: PreparedSnap, stamp: String?) {
        val id = "p${next++}"
        pictures[id] = photo.full
        change(meetup.id) {
            if (it.photos.size >= MeetupRules.MAX_PHOTOS) it else it.copy(photos = it.photos + MeetupPhoto(id, photo.thumb), stamps = if (stamp != null) it.stamps + (id to stamp) else it.stamps)
        }
    }

    override suspend fun removePhoto(meetup: MeetupLog, photoId: String) = change(meetup.id) { it.copy(photos = it.photos.filterNot { p -> p.id == photoId }, stamps = it.stamps - photoId) }

    override suspend fun reorder(meetup: MeetupLog, order: List<String>) = change(meetup.id) { m ->
        if (order.toSet() != m.photoIds.toSet()) m else m.copy(photos = order.map { id -> m.photos.first { it.id == id } })
    }

    override suspend fun delete(meetup: MeetupLog) {
        meetups.update { list -> list.filterNot { it.id == meetup.id } }
        foods.update { it - meetup.id }
    }


    val foods = MutableStateFlow<Map<String, List<FoodStop>>>(emptyMap())

    override fun observeFoods(meetupId: String): Flow<List<FoodStop>> = foods.map { it[meetupId].orEmpty() }

    override fun observeFoodPhoto(meetupId: String, foodId: String, photoId: String): Flow<ByteArray?> = foods.map { pictures[photoId] }

    private fun changeFood(meetupId: String, foodId: String, block: (FoodStop) -> FoodStop) =
        foods.update { all -> all + (meetupId to all[meetupId].orEmpty().map { if (it.id == foodId) block(it) else it }) }

    override suspend fun addFood(meetupId: String): String {
        val id = "f${next++}"
        foods.update { all -> all + (meetupId to all[meetupId].orEmpty() + FoodStop(id, "", createdAt = clock.instant())) }
        return id
    }

    override suspend fun editFood(meetupId: String, foodId: String, edit: FoodEdit) = changeFood(meetupId, foodId) { f ->
        var r = f.copy(
            name = edit.name?.let { MeetupRules.clean(it, MeetupRules.MAX_PLACE).orEmpty() } ?: f.name,
            address = edit.address?.let { MeetupRules.clean(it, MeetupRules.MAX_ADDRESS) } ?: f.address,
            lat = edit.lat ?: f.lat,
            lon = edit.lon ?: f.lon,
            remark = if (edit.remark != null) MeetupRules.clean(edit.remark, MeetupRules.MAX_REMARK) else f.remark,
            link = if (edit.link != null) MeetupRules.cleanLink(edit.link) else f.link,
        )
        edit.clear.forEach { field ->
            r = when (field) {
                "address" -> r.copy(address = null)
                "remark" -> r.copy(remark = null)
                "pin" -> r.copy(lat = null, lon = null)
                "link" -> r.copy(link = null)
                else -> r
            }
        }
        r
    }

    override suspend fun rateFood(meetupId: String, foodId: String, score: Int?) = changeFood(meetupId, foodId) { it.copy(myScore = score?.coerceIn(1, 10)) }

    override suspend fun removeFood(meetupId: String, food: FoodStop) = foods.update { all -> all + (meetupId to all[meetupId].orEmpty().filterNot { it.id == food.id }) }

    override suspend fun addFoodPhoto(meetupId: String, food: FoodStop, photo: PreparedSnap, stamp: String?) {
        val id = "p${next++}"
        pictures[id] = photo.full
        changeFood(meetupId, food.id) {
            if (it.photos.size >= MeetupRules.MAX_FOOD_PHOTOS) it else it.copy(photos = it.photos + MeetupPhoto(id, photo.thumb), stamps = if (stamp != null) it.stamps + (id to stamp) else it.stamps)
        }
    }

    override suspend fun removeFoodPhoto(meetupId: String, food: FoodStop, photoId: String) =
        changeFood(meetupId, food.id) { it.copy(photos = it.photos.filterNot { p -> p.id == photoId }, stamps = it.stamps - photoId) }
}
