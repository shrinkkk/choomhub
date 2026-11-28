package com.choomhub.app.feature.world

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.choomhub.app.core.common.SecondTicker
import com.choomhub.app.data.place.PlaceFinder
import com.choomhub.app.domain.model.CoupleNames
import com.choomhub.app.domain.model.MeetupLog
import com.choomhub.app.domain.model.PushEvent
import com.choomhub.app.domain.model.ShelfSong
import com.choomhub.app.domain.repository.MeetupLogRepository
import com.choomhub.app.domain.repository.Notifier
import com.choomhub.app.domain.repository.ProfileRepository
import com.choomhub.app.domain.repository.SongRepository
import com.choomhub.app.feature.world.atlas.AtlasPin
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

    /** A Google search for exactly an atlas pin's place (see [PlaceFinder.searchUrl]). */
    suspend fun searchUrl(pin: AtlasPin): String = placeFinder.searchUrl(pin.name.orEmpty(), pin.address, pin.lat.toDouble(), pin.lon.toDouble(), pin.link)
}
