package com.choomhub.app.feature.world.cabinet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choomhub.app.core.designsystem.component.ChoomHubTextField
import com.choomhub.app.core.designsystem.icon.PointIcons
import com.choomhub.app.core.designsystem.theme.ChoomHubTextStyles
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.data.place.PlaceRules
import com.choomhub.app.domain.model.FoodStop
import com.choomhub.app.domain.model.MeetupPlace
import com.choomhub.app.domain.model.MeetupRules

/**
 * One outlet in the editor: its name (FIND picks the exact outlet), your score out of ten, theirs,
 * the remark you share, and up to four photos of the food.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FoodEditor(
    index: Int,
    food: FoodStop,
    partner: String,
    onName: (String) -> Unit,
    onFind: (String) -> Unit,
    onRate: (Int) -> Unit,
    onRemark: (String) -> Unit,
    onTake: () -> Unit,
    onUpload: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = ChoomHubTheme.colors
    var name by rememberSaveable(food.id) { mutableStateOf(food.name) }
    var focused by remember { mutableStateOf(false) }
    // What's saved only replaces what's in the box while you're not typing in it.
    LaunchedEffect(food.name, focused) { if (!focused && food.name != name) name = food.name }
    var remark by rememberSaveable(food.id + "r") { mutableStateOf(food.remark.orEmpty()) }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, colors.lavender.copy(alpha = 0.2f), MaterialTheme.shapes.medium)
            .padding(12.dp)
            .testTag("food_editor_$index"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChoomHubTextField(
                value = name,
                onValueChange = { name = it.take(MeetupRules.MAX_PLACE); onName(name) },
                label = "Where we ate",
                large = false,
                supportingText = when {
                    food.hasPin -> listOfNotNull("Found ✓", PlaceRules.shortAddress(food.address, food.name)).joinToString(" · ")
                    food.link != null -> "Maps link saved ✓"
                    else -> "FIND it to pick the exact outlet"
                },
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.testTag("food_name_$index"),
            )
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Remove this place", onClick = onRemove).testTag("food_remove_$index"),
                contentAlignment = Alignment.Center,
            ) { Icon(PointIcons.Close, contentDescription = "Remove this place", tint = colors.textFaint, modifier = Modifier.size(16.dp)) }
        }
        Row(Modifier.padding(top = 6.dp)) { SmallAction("FIND THE OUTLET", "food_find_$index") { onFind(name) } }

        Text("YOUR SCORE", style = ChoomHubTextStyles.Eyebrow, color = colors.textSecondary, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        ScoreRow(food.myScore, onRate, Modifier.testTag("food_score_$index"))
        Text(
            "${partner.uppercase()}'S SCORE · ${food.theirScore?.toString() ?: "NOT YET"}",
            style = ChoomHubTextStyles.Eyebrow.copy(fontSize = 10.sp),
            color = colors.textFaint,
            modifier = Modifier.padding(top = 8.dp).testTag("food_their_score_$index"),
        )

        ChoomHubTextField(
            remark,
            { remark = it.take(MeetupRules.MAX_REMARK); onRemark(remark) },
            label = "A remark (you both share it)",
            singleLine = false,
            capitalization = KeyboardCapitalization.Sentences,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("food_remark_$index"),
        )

        Text("FOOD PHOTOS · ${food.photos.size} OF ${MeetupRules.MAX_FOOD_PHOTOS}", style = ChoomHubTextStyles.Eyebrow, color = colors.textSecondary, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            food.photos.forEachIndexed { i, p ->
                Box(Modifier.testTag("food_photo_${index}_$i")) {
                    MeetupPolaroid(p.thumb, 60.dp, listOf(-3f, 2f, -1.5f, 2.5f)[i % 4], stamp = food.stamps[p.id])
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-7).dp).size(22.dp).clip(CircleShape)
                            .background(Color(0xE6120E16)).border(1.dp, CabinetInk.Bone.copy(alpha = 0.5f), CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Take this photo out") { onRemovePhoto(p.id) }
                            .testTag("food_photo_remove_${index}_$i"),
                        contentAlignment = Alignment.Center,
                    ) { Icon(PointIcons.Close, contentDescription = "Take this photo out", tint = CabinetInk.Bone, modifier = Modifier.size(10.dp)) }
                }
            }
            if (food.photos.size < MeetupRules.MAX_FOOD_PHOTOS) {
                AddTile("◉", "TAKE", "food_take_$index", onTake)
                AddTile("↑", "UPLOAD", "food_upload_$index", onUpload)
            }
        }
    }
}

/** One to ten in a row of small rings; yours is filled in. Tap it again to take it back. */
@Composable
internal fun ScoreRow(score: Int?, onRate: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = ChoomHubTheme.colors
    Row(modifier.widthIn(max = 360.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..10).forEach { n ->
            val on = n == score
            Box(
                Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                    .background(if (on) colors.candle else Color.Transparent)
                    .border(1.dp, if (on) colors.candle else colors.lavender.copy(alpha = 0.3f), CircleShape)
                    .clickable(role = Role.RadioButton, onClickLabel = "Give it $n") { onRate(n) }
                    .semantics { selected = on }
                    .testTag("score_$n"),
                contentAlignment = Alignment.Center,
            ) {
                Text("$n", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "lnum"), color = if (on) Color(0xFF15111B) else colors.textSecondary, maxLines = 1)
            }
        }
    }
}

/**
 * An outlet on the date page: its name (tap the arrow for a Google search of that exact one), the
 * area, the average with each of your scores under it, the shared remark, and small polaroids.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FoodCard(
    index: Int,
    food: FoodStop,
    partner: String,
    thumb: (String) -> ByteArray?,
    onSearch: () -> Unit,
    onPhoto: (String) -> Unit,
) {
    val colors = ChoomHubTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, colors.candle.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("view_food_$index"),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "Search for it on Google", onClick = onSearch).testTag("view_food_search_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(food.name, style = MaterialTheme.typography.titleMedium, color = colors.textMain, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Icon(PointIcons.OpenOut, contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(15.dp))
                }
                PlaceRules.shortAddress(food.address, food.name)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textFaint) }
            }
            food.average?.let { avg ->
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 10.dp).semantics(mergeDescendants = true) {
                    contentDescription = "Average $avg out of 10. You ${food.myScore ?: "not yet"}, $partner ${food.theirScore ?: "not yet"}"
                }) {
                    Text(avg, style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "lnum", fontWeight = FontWeight.SemiBold), color = colors.candle, modifier = Modifier.testTag("view_food_average_$index"))
                    Text(
                        "YOU ${food.myScore ?: "–"} · ${partner.uppercase()} ${food.theirScore ?: "–"}",
                        style = ChoomHubTextStyles.Eyebrow.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        food.remark?.let {
            Text(it, style = ChoomHubTextStyles.Handwritten.copy(fontSize = 18.sp, lineHeight = 23.sp), color = colors.pink, modifier = Modifier.padding(top = 8.dp).testTag("view_food_remark_$index"))
        }
        if (food.photos.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                food.photos.forEachIndexed { i, p ->
                    Box(Modifier.clickable(role = Role.Button, onClickLabel = "See it bigger") { onPhoto(p.id) }.testTag("view_food_photo_${index}_$i")) {
                        MeetupPolaroid(thumb(p.id) ?: p.thumb, 64.dp, listOf(-3f, 2f, -1.5f, 2.5f)[i % 4], stamp = food.stamps[p.id])
                    }
                }
            }
        }
    }
}

/**
 * The day's places, top of the date page: numbered pins one above the other joined by a short
 * dotted line, like stops on a route. Each name opens a Google search of that exact place.
 */
@Composable
internal fun PlaceStack(places: List<MeetupPlace>, onSearch: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = ChoomHubTheme.colors
    val numbered = places.size > 1
    Column(modifier.semantics { contentDescription = "Places: " + places.mapIndexed { i, p -> "${i + 1} ${p.name.ifBlank { "a pin on the map" }}" }.joinToString(", ") }) {
        places.forEachIndexed { i, p ->
            if (i > 0) {
                // The dotted joiner, centred under the pins.
                Canvas(Modifier.padding(start = 11.dp).size(width = 2.dp, height = 16.dp)) {
                    drawLine(
                        colors.textSecondary.copy(alpha = 0.6f),
                        Offset(size.width / 2f, 0f),
                        Offset(size.width / 2f, size.height),
                        2.dp.toPx(),
                        StrokeCap.Round,
                        PathEffect.dashPathEffect(floatArrayOf(0.1f, 4.dp.toPx())),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClickLabel = "Search for it on Google") { onSearch(i) }
                    .padding(vertical = 2.dp)
                    .testTag("view_place_$i"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    if (numbered) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(PinWine), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "lnum"), color = colors.bone)
                        }
                    } else {
                        Canvas(Modifier.size(width = 18.dp, height = 24.dp)) { pushPin(Offset(size.width * 0.6f, size.height), 7.dp.toPx(), null, null, colors.bone, false) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name.ifBlank { "A pin on the map" }, style = MaterialTheme.typography.titleMedium, color = colors.textMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PlaceRules.shortAddress(p.address, p.name)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Icon(PointIcons.OpenOut, contentDescription = null, tint = colors.textFaint, modifier = Modifier.padding(start = 8.dp).size(16.dp))
            }
        }
    }
}

private val PinWine = Color(0xFF8E3350)
