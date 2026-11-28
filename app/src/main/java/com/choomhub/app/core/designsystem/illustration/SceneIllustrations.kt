package com.choomhub.app.core.designsystem.illustration

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.choomhub.app.core.designsystem.theme.ChoomHubColors
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme

private val NightPane = Color(0xFF141317)
private val Ink = InkPalette.Ink
private val Bone = InkPalette.Bone

/**
 * The shared cat, from behind, watching a crow through a rainy window.
 * Authored on a 100 x 88 grid.
 */
@Composable
fun WindowWatch(modifier: Modifier = Modifier) {
    val colors = ChoomHubTheme.colors
    Canvas(modifier) {
        val s = minOf(size.width / 100f, size.height / 88f)
        translate((size.width - 100f * s) / 2f, (size.height - 88f * s) / 2f) {
            scale(s, s, pivot = Offset.Zero) { drawWindowWatch(colors) }
        }
    }
}

private fun DrawScope.drawWindowWatch(colors: ChoomHubColors) {
    val pane = Rect(6f, 4f, 94f, 80f)
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(NightPane, colors.surfaceElevated), startY = pane.top, endY = pane.bottom),
        topLeft = pane.topLeft,
        size = pane.size,
        cornerRadius = CornerRadius(3f),
    )
    clipRect(pane.left, pane.top, pane.right, pane.bottom) {
        drawCrescentAt(Offset(66f, 26f), 8f, Bone.copy(alpha = 0.9f), glow = false)
        drawPath(
            Path().apply { moveTo(56f, 66f); cubicTo(70f, 64f, 82f, 67f, 96f, 63f) },
            Ink,
            style = Stroke(width = 2f, cap = StrokeCap.Round),
        )
        drawPerchedCrow(Offset(75f, 65.2f), height = 11f, rim = Bone.copy(alpha = 0.6f))
        drawRain(pane, Bone.copy(alpha = 0.22f), drops = 20, seed = 11, strokeWidth = 0.4f)
    }
    // Window frame in sketchy bone lines rather than a neat outline.
    val frame = Bone.copy(alpha = 0.55f)
    sketchLine(Offset(pane.left, pane.top), Offset(pane.right, pane.top), frame, 1.4f, 81)
    sketchLine(Offset(pane.left, pane.bottom), Offset(pane.right, pane.bottom), frame, 1.4f, 82)
    sketchLine(Offset(pane.left, pane.top), Offset(pane.left, pane.bottom), frame, 1.4f, 83)
    sketchLine(Offset(pane.right, pane.top), Offset(pane.right, pane.bottom), frame, 1.4f, 84)
    sketchLine(Offset(50f, pane.top), Offset(50f, pane.bottom), frame, 1.1f, 85)
    sketchLine(Offset(pane.left, 42f), Offset(pane.right, 42f), frame, 1.1f, 86)
    drawRect(Ink, Offset(0f, 78f), Size(100f, 8f))
    sketchLine(Offset(0f, 78f), Offset(100f, 78f), Bone.copy(alpha = 0.45f), 0.8f, 87)
    drip(Offset(14f, 86f), 4f, 0.9f, Ink)
    drip(Offset(88f, 86f), 2.5f, 0.8f, Ink)
    // Cat sits on the sill: grid feet at y = 94 map onto y = 79.
    placed(Offset(10f, 32f), 0.5f) { drawShadowCat(colors.lavender) }
}
