package com.choomhub.app.feature.focus

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.choomhub.app.core.designsystem.theme.LocalAmbientMotionEnabled
import com.choomhub.app.domain.model.FocusRules
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/** The laptop's colours: the room's own, kept dim. */
private object Lap {
    val Bezel = Color(0xFF1C1B22)
    val BezelEdge = Color(0xFF2B2B33)
    val Screen = Color(0xFF0F0C14)
    val Text = Color(0xFFB8B2BF)
    val Faint = Color(0xFF5A5466)
    val Dark = Color(0xFF2A2433)
    val Amber = Color(0xFFE89A4A)
    val Pink = Color(0xFFC4A3A8)
    val Leaf = Color(0xFF7D8C76)
    val Violet = Color(0xFFB59CD6)
}

/** Untouched this long, the laptop dims (a tap brings it back). */
internal const val LAPTOP_DIM_MS = 60_000L

/**
 * Your laptop: the quiet screen for while you focus. The timer, your next point, how they're
 * doing and the scoreboard, and nothing else moving. The screen stays on, and dims when it's
 * been left alone for a minute.
 */
@Composable
internal fun LaptopScreen(
    ui: LaptopUi,
    soundKind: AmbientKind?,
    onBack: () -> Unit,
    onBreak: () -> Unit,
    onSound: () -> Unit,
    onSettings: () -> Unit,
    onFocusingOn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var touchedAt by remember { mutableLongStateOf(0L) }
    var dim by remember { mutableStateOf(false) }
    KeepScreenOn(dim)
    LaunchedEffect(touchedAt) {
        dim = false
        delay(LAPTOP_DIM_MS)
        dim = true
    }
    LaptopFrame(
        modifier
            .testTag("focus_laptop")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            // A tap on a dimmed screen only wakes it.
                            if (dim) event.changes.forEach { it.consume() }
                            touchedAt = System.nanoTime()
                        }
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxSize()) {
            LaptopContent(ui, soundKind, onBack, onBreak, onSound, onSettings, onFocusingOn)
            if (dim) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).testTag("laptop_dimmed"))
        }
    }
}

@Composable
private fun LaptopContent(
    ui: LaptopUi,
    soundKind: AmbientKind?,
    onBack: () -> Unit,
    onBreak: () -> Unit,
    onSound: () -> Unit,
    onSettings: () -> Unit,
    onFocusingOn: () -> Unit,
) {
    val blink = LocalAmbientMotionEnabled.current
    // Spread out over the screen; on a short one it scrolls instead.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelTap("< BACK TO THE ROOM", onBack, "laptop_back")
                Spacer(Modifier.weight(1f))
                PixelText(ui.clock, Lap.Faint, Modifier.padding(horizontal = 8.dp))
                PixelTap("♪", onSound, "laptop_sound", color = if (soundKind != null) Lap.Violet else Lap.Faint)
                PixelTap("≡", onSettings, "laptop_settings")
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "Say what you're focusing on", onClick = onFocusingOn)
                        .testTag("laptop_focusing_on")
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelText("FOCUSING ON", Lap.Faint)
                    Spacer(Modifier.height(6.dp))
                    val on = ui.focusingOn
                    if (on == null) PixelText("TAP TO SAY WHAT YOU'RE ON", Lap.Faint) else LaptopLine(on, Lap.Text, pixel = 3.dp)
                }
                Spacer(Modifier.height(18.dp))
                val seconds = ui.sessionMs / 1000
                PixelText(
                    FocusRules.stopwatch(ui.sessionMs),
                    Lap.Text,
                    Modifier.testTag("laptop_timer"),
                    pixel = 9.dp,
                    // The colons fade slowly in and out (every two seconds), and hold still without motion.
                    colonAlpha = if (blink && (seconds / 2) % 2 == 1L) 0.3f else 1f,
                )
                Spacer(Modifier.height(18.dp))
                PixelBar(ui.pointProgress, Lap.Amber, Modifier.width(220.dp).testTag("laptop_point_bar"))
                Spacer(Modifier.height(8.dp))
                PixelText(ui.nextPoint, Lap.Faint)
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                PixelText(ui.partnerLine, Lap.Pink, Modifier.testTag("laptop_partner"))
                ui.partnerFocusingOn?.let { LaptopLine("ON: $it", Lap.Faint, pixel = 2.dp) }
                ui.togetherLine?.let { PixelText(it, Lap.Violet, Modifier.testTag("laptop_together")) }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Scoreboard(ui)
                Spacer(Modifier.height(16.dp))
                Column(Modifier.testTag("laptop_goal"), horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelText(ui.goalLine, if (ui.goalMet) Lap.Leaf else Lap.Faint)
                    Spacer(Modifier.height(6.dp))
                    PixelBar(ui.goalProgress, if (ui.goalMet) Lap.Leaf else Lap.Faint, Modifier.width(220.dp), segments = 24, height = 4.dp)
                }
                ui.nudge?.let {
                    Spacer(Modifier.height(12.dp))
                    PixelText(it, Lap.Faint.copy(alpha = 0.8f), Modifier.testTag("laptop_nudge"))
                }
            }
            PixelButton("TAKE A BREAK", onBreak, "laptop_break", Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun Scoreboard(ui: LaptopUi) {
    val nameWidth = 64.dp
    Column(
        Modifier.widthIn(max = 280.dp).fillMaxWidth().padding(horizontal = 8.dp).testTag("laptop_scores"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row {
            Spacer(Modifier.weight(1f))
            PixelText("YOU", Lap.Faint, Modifier.width(nameWidth))
            PixelText(ui.partnerName.take(6), Lap.Faint, Modifier.width(nameWidth))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lap.Dark))
        ui.scores.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText(row.label, Lap.Faint, Modifier.weight(1f))
                PixelText(row.mine, Lap.Text, Modifier.width(nameWidth), pixel = 3.dp)
                PixelText(row.theirs, Lap.Pink, Modifier.width(nameWidth), pixel = 3.dp)
            }
        }
    }
}

/** What someone typed: in the pixel letters when they can show it, otherwise plain (still dim) type. */
@Composable
private fun LaptopLine(text: String, color: Color, pixel: Dp) {
    if (text.uppercase(Locale.ROOT).all { it in GLYPHS }) {
        PixelText(text, color, pixel = pixel)
    } else {
        androidx.compose.material3.Text(text, color = color, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp), maxLines = 1)
    }
}

/** The laptop itself: a dark bezel with a camera dot, round a dim screen. */
@Composable
private fun LaptopFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .background(Lap.Bezel)
            .border(2.dp, Lap.BezelEdge)
            .padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(Lap.BezelEdge))
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Lap.Screen)) { content() }
        Spacer(Modifier.height(14.dp))
    }
}

/** Keeps the screen on while the laptop's open, and turns the brightness right down while it's dimmed. */
@Composable
private fun KeepScreenOn(dim: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(activity, dim) {
        val window = activity?.window
        window?.attributes = window.attributes.apply {
            screenBrightness = if (dim) DIM_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        onDispose {
            window?.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }
}

private const val DIM_BRIGHTNESS = 0.02f

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// ---------------------------------------------------------------------------------------------
// Pixel pieces, in the room's own lettering.

/**
 * Text in the room's 3×5 pixel font, each font pixel [pixel] across (snapped to whole screen
 * pixels so the edges stay hard). Letters it can't show are left blank; whatever doesn't fit
 * the width is cut off.
 */
@Composable
internal fun PixelText(text: String, color: Color, modifier: Modifier = Modifier, pixel: Dp = 2.dp, colonAlpha: Float = 1f) {
    val unit = with(LocalDensity.current) { pixel.roundToPx().coerceAtLeast(1) }
    val clean = remember(text) { text.uppercase(Locale.ROOT).map { if (it in GLYPHS) it else ' ' }.joinToString("") }
    Spacer(
        modifier
            .semantics { this.text = AnnotatedString(text) }
            .layout { measurable, constraints ->
                val w = (pixelTextWidth(clean) * unit).coerceAtMost(constraints.maxWidth).coerceAtLeast(constraints.minWidth)
                val h = (5 * unit).coerceAtLeast(constraints.minHeight)
                val inner = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { inner.place(0, 0) }
            }
            .drawBehind {
                var x = 0
                val u = unit.toFloat()
                for (c in clean) {
                    val g = GLYPHS.getValue(c)
                    val gw = g.first().length
                    if ((x + gw) * u > size.width + 0.5f) break
                    val tint = if (c == ':') color.copy(alpha = color.alpha * colonAlpha) else color
                    g.forEachIndexed { dy, row ->
                        row.forEachIndexed { dx, ch -> if (ch == '#') drawRect(tint, Offset((x + dx) * u, dy * u), Size(u, u)) }
                    }
                    x += gw + 1
                }
            },
    )
}

/** A progress bar made of little blocks. */
@Composable
private fun PixelBar(progress: Float, color: Color, modifier: Modifier = Modifier, segments: Int = 20, height: Dp = 8.dp) {
    Spacer(
        modifier.height(height).drawBehind {
            val gap = 2.dp.toPx()
            val w = (size.width - gap * (segments - 1)) / segments
            val lit = (progress.coerceIn(0f, 1f) * segments + 0.001f).toInt()
            for (i in 0 until segments) {
                drawRect(if (i < lit) color else Lap.Dark, Offset(i * (w + gap), 0f), Size(w, size.height))
            }
        },
    )
}

/** Pixel text you can tap. */
@Composable
private fun PixelTap(text: String, onClick: () -> Unit, tag: String, modifier: Modifier = Modifier, color: Color = Lap.Faint) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { PixelText(text, color) }
}

/** A boxed pixel button. */
@Composable
private fun PixelButton(text: String, onClick: () -> Unit, tag: String, modifier: Modifier = Modifier, color: Color = Lap.Text) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .border(1.dp, Lap.Faint)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { PixelText(text, color) }
}

// ---------------------------------------------------------------------------------------------
// The laptop's pop-ups.

/** A pop-up in the laptop's style: a little window on the dim screen. */
@Composable
private fun LaptopPanel(title: String, onDismiss: () -> Unit, tag: String, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .background(Lap.Bezel)
                .border(1.dp, Lap.BezelEdge)
                .padding(6.dp)
                .background(Lap.Screen)
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
                .testTag(tag),
        ) {
            PixelText(title, Lap.Text, pixel = 3.dp)
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

/** The sound bank: sounds made on the phone, the volume, or silence. */
@Composable
internal fun SoundBankPanel(
    kind: AmbientKind?,
    volume: Float,
    onChoose: (AmbientKind?) -> Unit,
    onVolume: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    LaptopPanel("SOUNDS", onDismiss, "focus_sound_bank") {
        val choices = listOf<AmbientKind?>(null) + AmbientKind.entries
        choices.forEach { k ->
            val chosen = k == kind
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable(role = Role.RadioButton) { onChoose(k) }
                    .testTag("sound_${k?.wire ?: "off"}"),
                contentAlignment = Alignment.CenterStart,
            ) {
                PixelText((if (chosen) "> " else "  ") + (k?.label ?: "silence"), if (chosen) Lap.Violet else Lap.Faint)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText("VOLUME", Lap.Faint, Modifier.weight(1f))
            PixelTap("-", { onVolume(((volume * 10).roundToInt() - 1) / 10f) }, "sound_quieter")
            PixelBar(volume, Lap.Violet, Modifier.width(80.dp).testTag("sound_volume"), segments = 10, height = 6.dp)
            PixelTap("+", { onVolume(((volume * 10).roundToInt() + 1) / 10f) }, "sound_louder")
        }
        Spacer(Modifier.height(16.dp))
        PixelButton("DONE", onDismiss, "sound_done", Modifier.align(Alignment.End))
    }
}

/** The laptop's settings, kept on this phone. */
@Composable
internal fun LaptopSettingsPanel(
    goalHours: Int,
    breakNudge: Boolean,
    openOnSit: Boolean,
    onGoal: (Int) -> Unit,
    onBreakNudge: (Boolean) -> Unit,
    onOpenOnSit: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    LaptopPanel("SETTINGS", onDismiss, "laptop_settings_panel") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText("DAILY GOAL", Lap.Faint, Modifier.weight(1f))
            PixelTap("-", { onGoal(goalHours - 1) }, "goal_less")
            PixelText("$goalHours H", Lap.Text, Modifier.testTag("goal_hours"))
            PixelTap("+", { onGoal(goalHours + 1) }, "goal_more")
        }
        SettingToggle("BREAK NUDGE AFTER 50 MIN", breakNudge, onBreakNudge, "setting_nudge")
        SettingToggle("OPEN WHEN I SIT DOWN", openOnSit, onOpenOnSit, "setting_open_on_sit")
        Spacer(Modifier.height(16.dp))
        PixelButton("DONE", onDismiss, "settings_done", Modifier.align(Alignment.End))
    }
}

@Composable
private fun SettingToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Switch) { onChange(!on) }.testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelText(label, Lap.Faint, Modifier.weight(1f))
        PixelText(if (on) "ON" else "OFF", if (on) Lap.Violet else Lap.Faint, Modifier.padding(start = 12.dp))
    }
}

/** What you're working on: one short line, which they see too. */
@Composable
internal fun FocusingOnPanel(current: String?, partnerName: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current.orEmpty()) }
    val save = {
        onSave(text)
        onDismiss()
    }
    LaptopPanel("FOCUSING ON", onDismiss, "laptop_focusing_on_panel") {
        PixelText("${partnerName.uppercase(Locale.ROOT)} SEES THIS TOO", Lap.Faint)
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it.replace('\n', ' ').take(FocusRules.MAX_FOCUSING_ON) },
            singleLine = true,
            textStyle = TextStyle(color = Lap.Text, fontFamily = FontFamily.Monospace, fontSize = 16.sp),
            cursorBrush = SolidColor(Lap.Violet),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth().border(1.dp, Lap.Faint).padding(12.dp).testTag("focusing_on_input"),
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (current != null) {
                PixelTap("CLEAR", {
                    onSave("")
                    onDismiss()
                }, "focusing_on_clear")
            }
            PixelButton("SAVE", save, "focusing_on_save")
        }
    }
}
