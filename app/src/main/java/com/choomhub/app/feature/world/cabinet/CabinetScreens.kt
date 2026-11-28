package com.choomhub.app.feature.world.cabinet

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.choomhub.app.core.designsystem.component.ChoomHubPrimaryButton
import com.choomhub.app.core.designsystem.component.ChoomHubSecondaryButton
import com.choomhub.app.core.designsystem.component.InkPanel
import com.choomhub.app.core.designsystem.illustration.GothicMotif
import com.choomhub.app.core.designsystem.illustration.GothicMotifArt
import com.choomhub.app.core.designsystem.theme.ChoomHubTextStyles
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.domain.model.MeetupRules
import com.choomhub.app.feature.pet.PetIcons
import com.choomhub.app.feature.world.MeetupRoute
import com.choomhub.app.feature.world.WorldViewModel
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
data object CabinetRoute

/**
 * The cabinet, a date to look at, and its editor. [onEditMeetup] opens the editor (new dates and
 * live ones go straight there); [onViewMeetup] opens a finished date to look at.
 */
fun NavGraphBuilder.cabinetScreens(contentPadding: PaddingValues, onEditMeetup: (String) -> Unit, onViewMeetup: (String) -> Unit, onBack: () -> Unit) {
    composable<CabinetRoute> { CabinetScreen(contentPadding, onEditMeetup, onBack, onViewMeetup = onViewMeetup) }
    composable<MeetupViewRoute> { MeetupViewScreen(contentPadding, onEditMeetup, onBack) }
    composable<MeetupRoute> { MeetupScreen(contentPadding, onBack) }
}

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)

internal fun LocalDate.long(): String = format(dayFormat)

@Composable
internal fun BackRow(onBack: () -> Unit, eyebrow: String) {
    val colors = ChoomHubTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack).testTag("world_back"),
            contentAlignment = Alignment.Center,
        ) { Icon(PetIcons.Back, contentDescription = "Back", tint = colors.textSecondary) }
        Text(eyebrow, style = ChoomHubTextStyles.Eyebrow, color = colors.textSecondary)
    }
}

// --- The cabinet ---

@Composable
fun CabinetScreen(contentPadding: PaddingValues, onOpenMeetup: (String) -> Unit, onBack: () -> Unit, viewModel: WorldViewModel = hiltViewModel(), onViewMeetup: (String) -> Unit = onOpenMeetup) {
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val colors = ChoomHubTheme.colors
    var choosing by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    if (choosing) {
        InkPanel({ choosing = false }, Modifier.testTag("cabinet_new")) {
            GothicMotifArt(GothicMotif.Candle, Modifier.size(64.dp))
            Text("Log a meetup", style = MaterialTheme.typography.headlineMedium, color = colors.textMain)
            Spacer(Modifier.height(16.dp))
            ChoomHubPrimaryButton("It's happening now", {
                choosing = false
                viewModel.startLive(onOpenMeetup)
            }, Modifier.fillMaxWidth().testTag("cabinet_live"))
            Text("Time together counts while you're out; add photos as you go.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            ChoomHubSecondaryButton("One from before", {
                choosing = false
                pickingDate = true
            }, Modifier.fillMaxWidth().testTag("cabinet_past"))
            Text("Pick the date, then type in the time you spent together.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
    }
    if (pickingDate) {
        DatePanel(viewModel.today(), onPick = { d -> pickingDate = false; viewModel.logPast(d, onOpenMeetup) }, onDismiss = { pickingDate = false })
    }
    val list = logs.orEmpty()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding())
            .testTag("screen_cabinet"),
    ) {
        Column(Modifier.padding(16.dp)) {
            BackRow(onBack, "EVERY TIME WE MET")
            Text("The Archive", style = MaterialTheme.typography.headlineMedium, color = colors.textMain)
            Spacer(Modifier.height(10.dp))
            list.firstOrNull { it.live }?.let { live ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.pink.copy(alpha = 0.1f))
                        .border(1.dp, colors.pink.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onOpenMeetup(live.id) }
                        .padding(12.dp)
                        .testTag("cabinet_live_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).background(colors.tomato, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Logging now · ${MeetupRules.duration(live.minutesAt(now) ?: 0)}", style = MaterialTheme.typography.titleSmall, color = colors.textMain)
                        Text(listOfNotNull(live.place, "${live.photos.size} photo${if (live.photos.size == 1) "" else "s"}").joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                    Text("OPEN", style = ChoomHubTextStyles.Eyebrow, color = colors.pink)
                }
            }
        }
        // The drawer: felt, with each meetup pinned in it.
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(CabinetInk.Felt, Color(0xFF231823)))).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (list.isEmpty()) {
                Text("Nothing pinned yet. Log the next time you meet, or one from before.", style = ChoomHubTextStyles.Handwritten, color = CabinetInk.Bone.copy(alpha = 0.8f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp))
            } else {
                val years = list.map { it.date.year }
                Text(
                    "${if (years.min() == years.max()) "${years.min()}" else "${years.min()} — ${years.max()}"} · ${list.size} ARCHIVED",
                    style = ChoomHubTextStyles.Eyebrow,
                    color = CabinetInk.Brass,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            list.forEachIndexed { i, m ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "Open") { if (m.live) onOpenMeetup(m.id) else onViewMeetup(m.id) }.testTag("specimen_${m.id}"),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box {
                        if (m.thumb != null) {
                            MeetupPolaroid(m.thumb, 112.dp, angle = if (i % 2 == 0) -3f else 2.5f, stamp = m.photos.firstOrNull()?.let { m.stamps[it.id] })
                        } else {
                            Box(Modifier.size(112.dp, 124.dp).rotate(if (i % 2 == 0) -3f else 2.5f).border(1.dp, CabinetInk.Bone.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                                Text("no photos", style = ChoomHubTextStyles.Handwritten, color = CabinetInk.Bone.copy(alpha = 0.5f))
                            }
                        }
                        BrassPin(Modifier.size(14.dp).align(Alignment.TopCenter).offset(y = (-4).dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        SpecimenLabel(
                            list.size - i,
                            listOf(
                                "Date" to m.date.long(),
                                "Locality" to m.place,
                                "Together" to (m.minutesAt(now)?.let(MeetupRules::duration)?.let { if (m.live) "$it, counting" else it }),
                                "Photos" to m.photos.size.takeIf { it > 0 }?.toString(),
                            ),
                            Modifier.fillMaxWidth().rotate(if (i % 2 == 0) 1f else -1f).padding(top = 8.dp),
                        )
                        BrassPin(Modifier.size(12.dp).align(Alignment.TopCenter).offset(y = 2.dp))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(16.dp)) { ChoomHubPrimaryButton("Log a meetup", { choosing = true }, Modifier.fillMaxWidth().testTag("cabinet_log")) }
    }
}
