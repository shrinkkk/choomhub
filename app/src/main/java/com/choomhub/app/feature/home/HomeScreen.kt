package com.choomhub.app.feature.home

import com.choomhub.app.domain.model.SpaceNameRules
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.choomhub.app.data.snap.CaptureFiles
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.choomhub.app.core.designsystem.component.SkyBackground
import com.choomhub.app.core.designsystem.illustration.HomeScenery
import com.choomhub.app.core.designsystem.theme.skyColorsFor
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.domain.model.AffectionKind
import com.choomhub.app.domain.model.CountdownState
import com.choomhub.app.feature.home.meetup.MeetupCountdownCard
import com.choomhub.app.feature.home.meetup.MeetupViewModel
import com.choomhub.app.domain.model.Mood
import com.choomhub.app.domain.model.PointBalances
import com.choomhub.app.domain.model.PointsRole
import com.choomhub.app.domain.model.SharedCatStatus
import com.choomhub.app.feature.home.component.GestureSection
import com.choomhub.app.feature.home.component.HomeHeader
import com.choomhub.app.feature.home.component.LatestSnapSection
import com.choomhub.app.feature.home.component.PartnerMoodCard
import com.choomhub.app.feature.home.component.PointsSection
import com.choomhub.app.feature.home.component.SampleDataNote
import com.choomhub.app.feature.home.component.SharedCatSection
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Stateful entry point: wires the ViewModel to [HomeContent]. */
@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    showMessage: suspend (String) -> Unit,
    onSetMood: () -> Unit = {},
    onComposeSnap: (Uri) -> Unit = {},
    onOpenSnap: (String) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
    meetupViewModel: MeetupViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spaceName by viewModel.spaceName.collectAsStateWithLifecycle()
    val countdown by meetupViewModel.countdown.collectAsStateWithLifecycle()
    val notice by viewModel.pendingNotice.collectAsStateWithLifecycle()
    val snapImage by viewModel.snapImage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Snaps are camera-only: the camera app writes into a file we share with it (no permission needed).
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCapture?.let(Uri::parse)
        pendingCapture = null
        if (saved && uri != null) onComposeSnap(uri)
    }

    LaunchedEffect(notice) {
        val text = notice ?: return@LaunchedEffect
        showMessage(text)
        viewModel.onNoticeShown()
    }

    HomeContent(
        state = state,
        contentPadding = contentPadding,
        spaceName = spaceName,
        onAffection = viewModel::onAffectionTapped,
        countdown = countdown,
        zone = meetupViewModel.zone,
        onScheduleMeetup = meetupViewModel::schedule,
        onClearMeetup = meetupViewModel::clear,
        onSetMood = onSetMood,
        snapImage = snapImage,
        onOpenSnap = onOpenSnap,
        onAward = viewModel::award,
        songSection = { m -> com.choomhub.app.feature.song.SongHomeSection(m) },
        onTakePhoto = {
            val uri = CaptureFiles.newCaptureUri(context)
            pendingCapture = uri.toString()
            try {
                takePhoto.launch(uri)
            } catch (e: ActivityNotFoundException) {
                pendingCapture = null
                scope.launch { showMessage("No camera app found on this phone.") }
            }
        },
    )
}

/** Stateless home screen, previewable and testable without Hilt. */
@Composable
fun HomeContent(
    state: HomeUiState,
    contentPadding: PaddingValues,
    onAffection: (AffectionKind) -> Unit,
    modifier: Modifier = Modifier,
    countdown: CountdownState? = CountdownState.NoneScheduled,
    zone: ZoneId = ZoneId.systemDefault(),
    onScheduleMeetup: (LocalDate, LocalTime) -> String? = { _, _ -> null },
    onClearMeetup: () -> Unit = {},
    onSetMood: () -> Unit = {},
    snapImage: ByteArray? = null,
    onOpenSnap: (String) -> Unit = {},
    onTakePhoto: () -> Unit = {},
    onAward: (amount: String, reason: String, takeAway: Boolean) -> String? = { _, _, _ -> null },
    songSection: @Composable (Modifier) -> Unit = {},
    spaceName: String = SpaceNameRules.DEFAULT,
) {
    when (state) {
        HomeUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is HomeUiState.Ready -> {
            val spacing = ChoomHubTheme.spacing
            Box(modifier.fillMaxSize().testTag("screen_home"), contentAlignment = Alignment.TopCenter) {
                // Fixed scene in the top-right corner, behind the scrolling content.
                HomeScenery(
                    phase = ChoomHubTheme.sky,
                    sky = skyColorsFor(ChoomHubTheme.sky),
                    modifier = Modifier
                        .offset(y = contentPadding.calculateTopPadding() + spacing.lg - 22.dp)
                        .fillMaxWidth()
                        .height(150.dp)
                        .testTag("home_scenery"),
                )
                LazyColumn(
                    // Cap width so the layout stays comfortable on tablets/foldables.
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().testTag("home_list"),
                    contentPadding = PaddingValues(
                        top = contentPadding.calculateTopPadding() + spacing.lg,
                        bottom = contentPadding.calculateBottomPadding() + spacing.xxl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
                ) {
                    val gutter = Modifier.padding(horizontal = spacing.screenGutter)
                    item(key = "header") {
                        HomeHeader(
                            title = spaceName,
                            dateLabel = state.dateLabel,
                            greeting = state.greeting,
                            viewerName = state.viewerName,
                            isSampleData = state.isSampleData,
                            modifier = gutter,
                        )
                    }
                    item(key = "meetup") {
                        MeetupCountdownCard(
                            state = countdown,
                            zone = zone,
                            onSchedule = onScheduleMeetup,
                            onClear = onClearMeetup,
                            modifier = gutter,
                        )
                    }
                    item(key = "partner") { PartnerMoodCard(state.partner, state.myMood, state.partnerName, onSetMood, gutter) }
                    item(key = "snap") {
                        LatestSnapSection(
                            snap = state.snap,
                            image = snapImage,
                            partnerName = state.partnerName,
                            mySnapLabel = state.mySnapLabel,
                            onOpen = onOpenSnap,
                            onTakePhoto = onTakePhoto,
                            modifier = gutter,
                        )
                    }
                    item(key = "song") { songSection(gutter) }
                    item(key = "gestures") { GestureSection(onAffection, state.lastReceived, state.lastSent, gutter) }
                    item(key = "points") { PointsSection(state.points, state.myRole, state.partnerName, state.lastAward, onAward, gutter) }
                    item(key = "cat") { SharedCatSection(state.cat, gutter) }
                    if (state.isSampleData) {
                        item(key = "sample") { SampleDataNote(gutter) }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF14121B, heightDp = 1600)
@Composable
private fun HomeContentPreview() {
    ChoomHubTheme {
        SkyBackground {
            HomeContent(
                state = HomeUiState.Ready(
                    greeting = "Evening",
                    dateLabel = "Tuesday, 24 November",
                    viewerName = null,
                    partner = PartnerMoodUi("Wren", Mood.Sleepy.option, "headphones on, ignoring the rain", "12 min ago"),
                    snap = SnapUi("s1", "Wren", "the crows are back on the wire", ZonedDateTime.now(), "47 min ago", isNew = true),
                    points = PointBalances(goodBoy = 128, goodGirl = 142),
                    myRole = PointsRole.GoodBoy,
                    partnerName = "Wren",
                    cat = SharedCatStatus(isAdopted = false, name = null),
                    isSampleData = true,
                ),
                contentPadding = PaddingValues(),
                onAffection = {},
            )
        }
    }
}
