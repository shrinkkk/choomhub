package com.choomhub.app.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choomhub.app.core.designsystem.component.ChoomHubPrimaryButton
import com.choomhub.app.core.designsystem.component.ChoomHubSecondaryButton
import com.choomhub.app.core.designsystem.component.ChoomHubTextField
import com.choomhub.app.core.designsystem.component.InkPanel
import com.choomhub.app.core.designsystem.component.InkQuietButton
import com.choomhub.app.core.designsystem.component.OneLineText
import com.choomhub.app.core.designsystem.icon.InkIcons
import com.choomhub.app.core.designsystem.illustration.GothicMotif
import com.choomhub.app.core.designsystem.illustration.GothicMotifArt
import com.choomhub.app.core.designsystem.theme.ChoomHubTextStyles
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.domain.model.SnapInfo
import com.choomhub.app.domain.model.SnapRules
import com.choomhub.app.feature.snaps.LockedNote

/**
 * A long-pressed snap in Memory Lane: make it its collection's cover, and tick every collection
 * it should be in (or name a new one, ticked at once). OK saves the ticks; the ones [partner] put
 * it in stay ticked under a padlock, as only they can take it out.
 */
@Composable
internal fun SnapCollectionsPanel(
    snap: SnapInfo,
    isCover: Boolean,
    collections: List<CollectionUi>,
    initial: Set<String>,
    partner: String,
    onMakeCover: () -> Unit,
    onCreate: (name: String, then: (String) -> Unit) -> Unit,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ChoomHubTheme.colors
    val spacing = ChoomHubTheme.spacing
    var chosen by rememberSaveable(snap.id) { mutableStateOf(initial.toList()) }
    var newName by rememberSaveable(snap.id) { mutableStateOf("") }
    val locked = snap.collections.filterNot(snap::canRemoveFrom).toSet()
    val addNew = {
        if (SnapRules.cleanCollectionName(newName) != null) {
            onCreate(newName) { id -> if (id !in chosen) chosen = chosen + id }
            newName = ""
        }
    }
    InkPanel(onDismiss, Modifier.testTag("snap_menu")) {
        // Scrolls as a whole, so OK stays in reach on a small screen with the keyboard up.
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        GothicMotifArt(GothicMotif.Moth, Modifier.size(72.dp))
        Spacer(Modifier.height(spacing.md))
        Text("This snap", style = MaterialTheme.typography.headlineMedium, color = colors.textMain, textAlign = TextAlign.Center)
        snap.caption?.let {
            Text(
                if (it.length > 48) it.take(47).trimEnd() + "…" else it,
                style = ChoomHubTextStyles.Handwritten,
                color = colors.pink,
                textAlign = TextAlign.Center,
            )
        }
        if (!isCover) {
            Spacer(Modifier.height(spacing.lg))
            ChoomHubSecondaryButton("Make it the cover", onMakeCover, Modifier.fillMaxWidth().testTag("snap_make_cover"))
        }
        Spacer(Modifier.height(spacing.lg))
        Text("KEPT IN", style = ChoomHubTextStyles.Eyebrow, color = colors.textSecondary, modifier = Modifier.fillMaxWidth())
        Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
            collections.forEachIndexed { i, c ->
                val isLocked = c.id in locked
                CollectionCheckRow(
                    name = c.name,
                    checked = isLocked || c.id in chosen,
                    locked = isLocked,
                    tag = "snap_keep_${c.name}",
                ) { on ->
                    chosen = if (on) {
                        if (chosen.size < SnapRules.MAX_COLLECTIONS_PER_SNAP) chosen + c.id else chosen
                    } else {
                        chosen - c.id
                    }
                }
                if (i < collections.lastIndex) HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
            }
        }
        if (locked.isNotEmpty()) {
            Spacer(Modifier.height(spacing.sm))
            LockedNote(partner, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChoomHubTextField(
                value = newName,
                onValueChange = { newName = it.take(SnapRules.MAX_COLLECTION_NAME) },
                label = "New collection",
                supportingText = "${newName.length}/${SnapRules.MAX_COLLECTION_NAME}",
                onDone = addNew,
                large = false,
                modifier = Modifier.weight(1f).testTag("snap_menu_new_collection"),
            )
            TextButton(onClick = addNew, modifier = Modifier.testTag("snap_menu_new_collection_add")) {
                OneLineText("ADD", style = MaterialTheme.typography.labelLarge, color = colors.lavender)
            }
        }
        Spacer(Modifier.height(spacing.md))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ChoomHubPrimaryButton("OK", { onDone(chosen.toSet() + locked) }, Modifier.fillMaxWidth().testTag("snap_keep_ok"))
            InkQuietButton("Never mind", onDismiss, Modifier.testTag("dialog_dismissive"))
        }
        }
    }
}

/** An inked tick box and its words (a collection's name, with a padlock when it isn't yours to untick; or a choice). */
@Composable
internal fun CollectionCheckRow(name: String, checked: Boolean, locked: Boolean, tag: String, singleLine: Boolean = true, onChange: (Boolean) -> Unit) {
    val colors = ChoomHubTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = !locked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = MaterialTheme.shapes.extraSmall
        Box(
            Modifier
                .alpha(if (locked) 0.55f else 1f)
                .size(20.dp)
                .background(if (checked) colors.pink.copy(alpha = 0.16f) else colors.surface, shape)
                .border(1.5.dp, if (checked) colors.pink else colors.textFaint, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Canvas(Modifier.size(12.dp)) {
                    val w = size.width
                    val tick = Path().apply {
                        moveTo(w * 0.15f, w * 0.55f)
                        lineTo(w * 0.42f, w * 0.78f)
                        lineTo(w * 0.86f, w * 0.24f)
                    }
                    drawPath(tick, colors.pink, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (checked && !locked) colors.textMain else colors.textSecondary,
            maxLines = if (singleLine) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (locked) Icon(InkIcons.Padlock, contentDescription = "Only they can take it out", tint = colors.textSecondary, modifier = Modifier.size(17.dp))
    }
}
