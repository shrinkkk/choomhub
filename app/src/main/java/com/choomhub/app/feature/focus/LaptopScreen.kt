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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.choomhub.app.core.designsystem.theme.LocalAmbientMotionEnabled
import com.choomhub.app.core.designsystem.theme.MonoFamily
import com.choomhub.app.domain.model.FocusRules
import com.choomhub.app.domain.model.FocusState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** The laptop's colours: the room's own, kept dim. */
private object Lap {
    val Bezel = Color(0xFF1C1B22)
    val BezelEdge = Color(0xFF2B2B33)
    val Screen = Color(0xFF0F0C14)
    val Line = Color(0xFF29242F)
    val Text = Color(0xFFE6E1EA)
    val Soft = Color(0xFFB8B2BF)
    val Faint = Color(0xFF8A8494)
    val Track = Color(0xFF24202B)
    val Bar = Color(0xFF8E78B0)
    val Violet = Color(0xFFA48FC8)
    val Leaf = Color(0xFF8FBF7F)
    val Amber = Color(0xFFE0A35A)
}

/** The laptop's type: the app's typewriter mono throughout. */
private fun mono(size: TextUnit, color: Color, bold: Boolean = false, spacing: TextUnit = 0.sp) =
    TextStyle(fontFamily = MonoFamily, fontSize = size, color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, letterSpacing = spacing)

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
    autoDim: Boolean = false,
) {
    var touchedAt by remember { mutableLongStateOf(0L) }
    var dim by remember { mutableStateOf(false) }
    KeepScreenOn(dim)
    LaunchedEffect(touchedAt, autoDim) {
        dim = false
        if (!autoDim) return@LaunchedEffect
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
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Quiet("‹ back to the room", onBack, "laptop_back")
                Spacer(Modifier.weight(1f))
                Text(ui.clock, style = mono(13.sp, Lap.Faint), modifier = Modifier.padding(horizontal = 6.dp))
                Quiet("···", onSettings, "laptop_settings")
            }
            // Everything else stays together in the middle, as one calm block.
            Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClickLabel = "Say what you're focusing on", onClick = onFocusingOn)
                        .testTag("laptop_focusing_on")
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("FOCUSING ON", style = mono(11.sp, Lap.Faint, spacing = 1.5.sp))
                    Spacer(Modifier.height(4.dp))
                    val on = ui.focusingOn
                    Text(
                        on ?: "tap to add",
                        style = if (on == null) mono(15.sp, Lap.Faint) else mono(16.sp, Lap.Text, bold = true),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(18.dp))
                val seconds = ui.sessionMs / 1000
                // The colons fade slowly in and out (every two seconds), and hold still without motion.
                val colons = Lap.Text.copy(alpha = if (blink && (seconds / 2) % 2 == 1L) 0.35f else 1f)
                Text(
                    buildAnnotatedString {
                        FocusRules.stopwatch(ui.sessionMs).forEach { c ->
                            if (c == ':') withStyle(SpanStyle(color = colons)) { append(c) } else append(c)
                        }
                    },
                    style = mono(56.sp, Lap.Text, bold = true),
                    maxLines = 1,
                    modifier = Modifier.testTag("laptop_timer"),
                )
                Spacer(Modifier.height(18.dp))
                Bar(ui.pointProgress, Lap.Bar, Modifier.fillMaxWidth().testTag("laptop_point_bar"))
                Spacer(Modifier.height(10.dp))
                Text(ui.nextPoint, style = mono(13.sp, Lap.Faint))
                Spacer(Modifier.height(28.dp))
                PartnerBox(ui)
                ui.togetherLine?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, style = mono(13.sp, Lap.Violet), modifier = Modifier.testTag("laptop_together"))
                }
                Spacer(Modifier.height(28.dp))
                Scoreboard(ui)
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().testTag("laptop_goal")) {
                    Text(ui.goalLine, style = mono(12.sp, if (ui.goalMet) Lap.Leaf else Lap.Faint))
                    Spacer(Modifier.height(6.dp))
                    Bar(ui.goalProgress, if (ui.goalMet) Lap.Leaf else Lap.Faint, Modifier.fillMaxWidth(), height = 3.dp)
                }
                ui.nudge?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, style = mono(12.sp, Lap.Faint), modifier = Modifier.testTag("laptop_nudge"))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Boxed("take a break", onBreak, "laptop_break", Modifier.weight(1f), bold = true)
                Boxed(if (soundKind != null) "♪ on" else "♪ off", onSound, "laptop_sound", color = if (soundKind != null) Lap.Soft else Lap.Faint)
            }
        }
    }
}

/** Their line, boxed, with a dot for where they are (and what they're on, if they said). */
@Composable
private fun PartnerBox(ui: LaptopUi) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Lap.Line, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dot = when (ui.partnerState) {
                FocusState.Focusing -> Lap.Leaf
                FocusState.OnBreak -> Lap.Amber
                FocusState.Away -> Lap.Faint.copy(alpha = 0.5f)
            }
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Text(
                ui.partnerLine,
                style = mono(13.sp, Lap.Text, bold = true),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("laptop_partner"),
            )
        }
        ui.partnerFocusingOn?.let {
            Spacer(Modifier.height(4.dp))
            Text("on $it", style = mono(12.sp, Lap.Faint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 17.dp))
        }
    }
}

@Composable
private fun Scoreboard(ui: LaptopUi) {
    Column(Modifier.fillMaxWidth().testTag("laptop_scores"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Spacer(Modifier.weight(1f))
            ScoreCell("YOU", mono(11.sp, Lap.Faint, spacing = 1.sp))
            ScoreCell(ui.partnerName.uppercase(), mono(11.sp, Lap.Faint, spacing = 1.sp))
        }
        ui.scores.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, style = mono(14.sp, Lap.Soft), modifier = Modifier.weight(1f))
                ScoreCell(row.mine, mono(14.sp, Lap.Text, bold = true))
                ScoreCell(row.theirs, mono(14.sp, Lap.Text, bold = true))
            }
        }
    }
}

@Composable
private fun ScoreCell(text: String, style: TextStyle) {
    Text(text, style = style, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.width(64.dp).padding(start = 10.dp))
}

/** A thin rounded progress bar. */
@Composable
private fun Bar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(Lap.Track)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(height)).background(color))
    }
}

/** Quiet text you can tap. */
@Composable
private fun Quiet(text: String, onClick: () -> Unit, tag: String, color: Color = Lap.Faint) {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = mono(13.sp, color), maxLines = 1) }
}

/** A button with a thin rounded outline. */
@Composable
private fun Boxed(text: String, onClick: () -> Unit, tag: String, modifier: Modifier = Modifier, color: Color = Lap.Text, bold: Boolean = false) {
    Box(
        modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, Lap.Line, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = mono(14.sp, color, bold = bold), maxLines = 1) }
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
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Lap.Screen)) { content() }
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
// The laptop's pop-ups.

/** A pop-up in the laptop's style: a little window on the dim screen. */
@Composable
private fun LaptopPanel(title: String, onDismiss: () -> Unit, tag: String, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Lap.Screen)
                .border(1.dp, Lap.BezelEdge, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .testTag(tag),
        ) {
            Text(title, style = mono(11.sp, Lap.Faint, spacing = 1.5.sp))
            Spacer(Modifier.height(12.dp))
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.RadioButton) { onChoose(k) }
                    .testTag("sound_${k?.wire ?: "off"}")
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (chosen) Lap.Violet else Lap.Track))
                Spacer(Modifier.width(12.dp))
                Text(k?.label ?: "silence", style = mono(15.sp, if (chosen) Lap.Text else Lap.Soft, bold = chosen))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("volume", style = mono(13.sp, Lap.Faint), modifier = Modifier.padding(start = 8.dp).weight(1f))
            Quiet("−", { onVolume(((volume * 10).roundToInt() - 1) / 10f) }, "sound_quieter", Lap.Soft)
            Bar(volume, Lap.Bar, Modifier.width(90.dp).testTag("sound_volume"))
            Quiet("+", { onVolume(((volume * 10).roundToInt() + 1) / 10f) }, "sound_louder", Lap.Soft)
        }
        Spacer(Modifier.height(16.dp))
        Boxed("done", onDismiss, "sound_done", Modifier.align(Alignment.End))
    }
}

/** The laptop's settings, kept on this phone. */
@Composable
internal fun LaptopSettingsPanel(
    goalHours: Int,
    breakNudge: Boolean,
    openOnSit: Boolean,
    autoDim: Boolean,
    onGoal: (Int) -> Unit,
    onBreakNudge: (Boolean) -> Unit,
    onOpenOnSit: (Boolean) -> Unit,
    onAutoDim: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    LaptopPanel("SETTINGS", onDismiss, "laptop_settings_panel") {
        Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("daily goal", style = mono(14.sp, Lap.Soft), modifier = Modifier.weight(1f))
            Quiet("−", { onGoal(goalHours - 1) }, "goal_less", Lap.Soft)
            Text("${goalHours}h", style = mono(14.sp, Lap.Text, bold = true), modifier = Modifier.testTag("goal_hours"))
            Quiet("+", { onGoal(goalHours + 1) }, "goal_more", Lap.Soft)
        }
        SettingToggle("break nudge after 50 min", breakNudge, onBreakNudge, "setting_nudge")
        SettingToggle("open when I sit down", openOnSit, onOpenOnSit, "setting_open_on_sit")
        SettingToggle("dim when left alone", autoDim, onAutoDim, "setting_auto_dim")
        Spacer(Modifier.height(16.dp))
        Boxed("done", onDismiss, "settings_done", Modifier.align(Alignment.End))
    }
}

@Composable
private fun SettingToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Switch) { onChange(!on) }.testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = mono(14.sp, Lap.Soft), modifier = Modifier.weight(1f))
        Text(if (on) "on" else "off", style = mono(14.sp, if (on) Lap.Violet else Lap.Faint, bold = on), modifier = Modifier.padding(start = 12.dp))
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
        Text("$partnerName sees this too", style = mono(13.sp, Lap.Faint))
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it.replace('\n', ' ').take(FocusRules.MAX_FOCUSING_ON) },
            singleLine = true,
            textStyle = mono(16.sp, Lap.Text),
            cursorBrush = SolidColor(Lap.Violet),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Lap.Line, RoundedCornerShape(8.dp))
                .padding(14.dp)
                .testTag("focusing_on_input"),
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (current != null) {
                Quiet("clear", {
                    onSave("")
                    onDismiss()
                }, "focusing_on_clear")
            }
            Boxed("save", save, "focusing_on_save", bold = true)
        }
    }
}
