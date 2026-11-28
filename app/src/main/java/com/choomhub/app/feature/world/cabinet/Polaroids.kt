package com.choomhub.app.feature.world.cabinet

import com.choomhub.app.core.designsystem.icon.PointIcons
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choomhub.app.core.designsystem.component.PolaroidFilter
import com.choomhub.app.core.designsystem.component.SnapPhoto
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme

/** A photo in the app's polaroid look. */
@Composable
internal fun MeetupPolaroid(bytes: ByteArray?, width: Dp, modifier: Modifier = Modifier, angle: Float = 0f, stamp: String? = null) {
    val colors = ChoomHubTheme.colors
    Box(
        modifier
            .rotate(angle)
            .shadow(6.dp)
            .background(colors.bone)
            .padding(start = width * 0.06f, end = width * 0.06f, top = width * 0.06f, bottom = width * 0.2f)
            .width(width * 0.88f),
    ) {
        SnapPhoto(bytes, aspect = 1f, contentDescription = null, colorFilter = PolaroidFilter.colorFilter, modifier = Modifier.fillMaxWidth())
        if (stamp != null) FilmStamp(stamp, (width.value * 0.11f).sp, Modifier.align(Alignment.BottomEnd).padding(end = width * 0.05f, bottom = width * 0.03f))
    }
}

internal val FilmOrange = Color(0xFFFF9838)

/**
 * The digits an old film camera prints in the corner, in its own blocky dot-matrix font (each
 * figure five dots wide, seven tall), pale orange, no glow. For photos taken while the date was
 * live: "21:43".
 */
@Composable
internal fun FilmStamp(text: String, size: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    // A little smaller than [size]; square dots, the figures set just a touch further apart.
    val height = with(androidx.compose.ui.platform.LocalDensity.current) { size.toDp() } * 0.62f
    val cell = height / 7f
    val width = cell * (text.sumOf { (FilmGlyphs[it]?.first()?.length ?: 3).toDouble() + FILM_GAP }.toFloat() - FILM_GAP)
    Canvas(
        modifier.size(width, height)
            .semantics { contentDescription = "Taken at $text" }
            .testTag("film_stamp"),
    ) {
        val ch = this.size.height / 7f
        val cw = ch
        var x = 0f
        text.forEach { glyph ->
            val rows = FilmGlyphs[glyph] ?: List(7) { "   " }
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { k, bit ->
                    if (bit == '1') {
                        // A faint glow round each dot first, like light bleeding into the film.
                        listOf(0.8f to 0.07f, 0.45f to 0.11f).forEach { (grow, alpha) ->
                            drawRoundRect(
                                FilmOrange.copy(alpha = alpha),
                                Offset(x + k * cw - ch * grow, r * ch - ch * grow),
                                Size(cw + ch * grow * 2f, ch + ch * grow * 2f),
                                CornerRadius(ch * (0.42f + grow)),
                            )
                        }
                        // Round-cornered dots just touching, so they run together into chunky
                        // strokes with small notches, like the light through the camera's mask.
                        drawRoundRect(
                            FilmOrange.copy(alpha = 0.88f + ((r * 7 + k) % 3) * 0.04f),
                            Offset(x + k * cw - cw * 0.03f, r * ch - ch * 0.04f),
                            Size(cw * 1.06f, ch * 1.08f),
                            CornerRadius(ch * 0.42f),
                        )
                    }
                }
            }
            x += (rows.first().length + FILM_GAP) * cw
        }
    }
}

/** Space between the figures, in dots: a little more than one. */
private const val FILM_GAP = 1.4f

/** The film stamp's figures, five by seven ('1' is a dot). */
private val FilmGlyphs: Map<Char, List<String>> = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to listOf("11111", "00010", "00100", "00010", "00001", "10001", "01110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    ':' to listOf("0", "0", "1", "0", "1", "0", "0"),
    ' ' to listOf("00", "00", "00", "00", "00", "00", "00"),
    '\'' to listOf("1", "1", "0", "0", "0", "0", "0"),
)

/**
 * The small cross just over a photo's corner (place it with [modifier]'s alignment), [overhang]
 * past it: asks to take the photo out.
 */
@Composable
internal fun PhotoCross(tag: String, modifier: Modifier = Modifier, size: Dp = 24.dp, overhang: Dp = 8.dp, cross: Dp = 11.dp, onClick: () -> Unit) {
    Box(
        modifier
            .offset(x = overhang, y = -overhang)
            .size(size)
            .clip(CircleShape)
            .background(Color(0xE6120E16))
            .border(1.dp, CabinetInk.Bone.copy(alpha = 0.5f), CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Take this photo out", onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(PointIcons.Close, contentDescription = "Take this photo out", tint = CabinetInk.Bone, modifier = Modifier.size(cross)) }
}

/** A round cross button beside a row (a place, an outlet, a line) that takes it out. */
@Composable
internal fun RemoveButton(label: String, tag: String, size: Dp = 40.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(PointIcons.Close, contentDescription = label, tint = ChoomHubTheme.colors.textFaint, modifier = Modifier.size(16.dp)) }
}
