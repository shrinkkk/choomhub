package com.choomhub.app.feature.world.cabinet

import androidx.compose.ui.semantics.selected
import com.choomhub.app.data.place.PlaceRules
import com.choomhub.app.data.place.FoundPlace
import com.choomhub.app.feature.world.atlas.AtlasPin
import com.choomhub.app.feature.world.atlas.DelhiAtlas
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import com.choomhub.app.core.designsystem.component.OneLineText
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.choomhub.app.core.designsystem.component.ChoomHubPrimaryButton
import com.choomhub.app.core.designsystem.component.ChoomHubTextField
import com.choomhub.app.core.designsystem.component.InkPanel
import com.choomhub.app.core.designsystem.theme.ChoomHubTextStyles
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.domain.model.MeetupRules
import com.choomhub.app.feature.world.MeetupViewModel
import java.util.Locale

/** Which of the spots with that name it was (or, with one match, whether it's the right one). */
@Composable
internal fun PlaceChoicesPanel(c: MeetupViewModel.PlaceChoices, onChoose: (FoundPlace?) -> Unit, onPinMyself: () -> Unit) {
    val colors = ChoomHubTheme.colors
    InkPanel({ onChoose(null) }, Modifier.testTag("place_choices")) {
        Text(if (c.options.size == 1) "Is this the one?" else "Which one?", style = MaterialTheme.typography.headlineSmall, color = colors.textMain, textAlign = TextAlign.Center)
        Text(if (c.options.size == 1) "check the area" else "${c.options.size} found for \u201c${c.typed}\u201d", style = ChoomHubTextStyles.Handwritten, color = colors.pink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
        c.options.forEachIndexed { i, option ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.surface)
                    .border(1.dp, colors.lavender.copy(alpha = 0.2f), MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { onChoose(option) }
                    .padding(14.dp)
                    .testTag("place_choice_$i"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Where in Delhi it is, at a glance.
                    DelhiAtlas(
                        listOf(AtlasPin("c$i", option.lon.toFloat(), option.lat.toFloat())),
                        Modifier.size(64.dp).clip(MaterialTheme.shapes.small),
                        selected = "c$i",
                        small = true,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(option.name ?: c.typed, style = MaterialTheme.typography.titleSmall, color = colors.textMain)
                        PlaceRules.shortAddress(option.address, option.name)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.bone) }
                        Text(option.address ?: "%.4f, %.4f".format(Locale.ENGLISH, option.lat, option.lon), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        }
        Text(
            "Not here? Search with other words, or paste its Google Maps link instead. Or pin it yourself.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textFaint,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (c.foodId == null) {
            TextButton({ onPinMyself() }, Modifier.fillMaxWidth().testTag("place_choice_pin")) {
                OneLineText(if (c.options.size == 1) "NOT THIS ONE · PIN IT MYSELF" else "NONE OF THESE · PIN IT MYSELF", style = MaterialTheme.typography.labelLarge, color = colors.lavender)
            }
        } else {
            TextButton({ onChoose(null) }, Modifier.fillMaxWidth().testTag("place_choice_none")) {
                OneLineText("NONE OF THESE · KEEP THE NAME", style = MaterialTheme.typography.labelLarge, color = colors.lavender)
            }
        }
        Text("Places from OpenStreetMap (© contributors) and your phone's maps", style = MaterialTheme.typography.labelSmall, color = colors.textFaint, textAlign = TextAlign.Center)
    }
}

/**
 * Finding a place on the map: type what to look up (the name you gave it stays as it is), or
 * paste the place's Google Maps link, which also becomes what tapping the place opens.
 */
@Composable
internal fun FindPanel(
    finding: MeetupViewModel.Finding,
    searching: Boolean,
    error: String?,
    onSearch: (String) -> Unit,
    onLink: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ChoomHubTheme.colors
    var query by rememberSaveable(finding) { mutableStateOf(finding.initial) }
    var link by rememberSaveable(finding) { mutableStateOf("") }
    InkPanel(onDismiss, Modifier.testTag("find_panel")) {
        // Scrolls, so the link box stays in reach on a small screen with the keyboard up.
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (finding.foodId != null) "Find the outlet" else "Find it on the map", style = MaterialTheme.typography.headlineSmall, color = colors.textMain, textAlign = TextAlign.Center)
        Text("the name you gave it stays", style = ChoomHubTextStyles.Handwritten, color = colors.pink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        ChoomHubTextField(
            query,
            { query = it.take(120) },
            label = "Look up (add the area if you like)",
            large = false,
            onDone = { onSearch(query) },
            modifier = Modifier.fillMaxWidth().testTag("find_query"),
        )
        ChoomHubPrimaryButton(if (searching) "Looking…" else "Search", { if (!searching) onSearch(query) }, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("find_search"))
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(colors.lavender.copy(alpha = 0.2f)))
            Text("  OR  ", style = ChoomHubTextStyles.Eyebrow, color = colors.textFaint)
            Box(Modifier.weight(1f).height(1.dp).background(colors.lavender.copy(alpha = 0.2f)))
        }
        ChoomHubTextField(
            link,
            { link = it.take(MeetupRules.MAX_LINK + 200) },
            label = "Paste a Google Maps link",
            large = false,
            keyboardType = KeyboardType.Uri,
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
            onDone = { if (link.isNotBlank()) onLink(link) },
            modifier = Modifier.fillMaxWidth().testTag("find_link"),
        )
        Text("In Maps: open the place, tap Share, Copy link. Tapping the place here then searches Google for that exact one.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint, modifier = Modifier.padding(top = 4.dp))
        TextButton({ if (link.isNotBlank() && !searching) onLink(link) }, Modifier.fillMaxWidth().testTag("find_use_link")) {
            OneLineText("USE THIS LINK", style = MaterialTheme.typography.labelLarge, color = colors.lavender)
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.pink, textAlign = TextAlign.Center, modifier = Modifier.testTag("find_error")) }
        }
    }
}
