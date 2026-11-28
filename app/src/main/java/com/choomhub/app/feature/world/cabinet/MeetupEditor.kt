package com.choomhub.app.feature.world.cabinet

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.focus.onFocusChanged
import com.choomhub.app.data.place.PlaceRules
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.choomhub.app.domain.model.MeetupPhoto
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import com.choomhub.app.domain.model.MeetupPlace
import androidx.compose.ui.graphics.graphicsLayer
import com.choomhub.app.core.designsystem.component.OneLineText
import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.choomhub.app.core.designsystem.component.ChoomHubPrimaryButton
import com.choomhub.app.core.designsystem.component.ChoomHubTextField
import com.choomhub.app.core.designsystem.component.InkDialog
import com.choomhub.app.core.designsystem.component.InkPanel
import com.choomhub.app.core.designsystem.component.PillBadge
import com.choomhub.app.core.designsystem.illustration.GothicMotif
import com.choomhub.app.core.designsystem.illustration.GothicMotifArt
import com.choomhub.app.core.designsystem.theme.ChoomHubTextStyles
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.data.snap.CaptureFiles
import com.choomhub.app.domain.model.MeetupActivity
import com.choomhub.app.domain.model.MeetupRules
import com.choomhub.app.feature.world.MeetupViewModel
import com.choomhub.app.feature.world.atlas.AtlasPicker

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MeetupScreen(contentPadding: PaddingValues, onBack: () -> Unit, viewModel: MeetupViewModel = hiltViewModel()) {
    val m by viewModel.meetup.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val colors = ChoomHubTheme.colors
    val context = LocalContext.current
    val meetup = m ?: run {
        Box(Modifier.fillMaxSize().padding(contentPadding).padding(16.dp)) { BackRow(onBack, "THE ARCHIVE") }
        return
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pinning by rememberSaveable { mutableStateOf<Int?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val firsts by viewModel.firsts.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCapture?.let(Uri::parse)
        pendingCapture = null
        if (saved && uri != null) viewModel.addPhotos(listOf(uri), fromCamera = true)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MeetupRules.MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) viewModel.addPhotos(uris)
    }
    val places by viewModel.places.collectAsStateWithLifecycle()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val foods by viewModel.foods.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    var draggingPlace by remember { mutableStateOf<Int?>(null) }
    var activePlace by rememberSaveable { mutableIntStateOf(0) }
    val finding by viewModel.finding.collectAsStateWithLifecycle()
    val findError by viewModel.findError.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    var placeDrag by remember { mutableFloatStateOf(0f) }
    val placeHeights = remember { mutableStateMapOf<Int, Int>() }
    var removingFoodPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var removingFood by rememberSaveable { mutableStateOf<String?>(null) }
    var photoForFood by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFoodCapture by rememberSaveable { mutableStateOf<String?>(null) }
    val takeFoodPhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingFoodCapture?.let(Uri::parse)
        val food = photoForFood
        pendingFoodCapture = null
        if (saved && uri != null && food != null) viewModel.addFoodPhotos(food, listOf(uri), fromCamera = true)
    }
    val pickFood = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MeetupRules.MAX_FOOD_PHOTOS)) { uris ->
        val food = photoForFood
        if (uris.isNotEmpty() && food != null) viewModel.addFoodPhotos(food, uris)
    }
    var locatingFor by rememberSaveable { mutableIntStateOf(0) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) viewModel.useHere(locatingFor)
    }
    if (pickingDate) DatePanel(meetup.date, onPick = { pickingDate = false; viewModel.setDate(it) }, onDismiss = { pickingDate = false })
    pinning?.let { index ->
        val place = places.getOrNull(index)
        InkPanel({ pinning = null }, Modifier.testTag("pin_panel")) {
            Text("Tap where it was", style = MaterialTheme.typography.headlineSmall, color = colors.textMain)
            place?.name?.takeIf { it.isNotBlank() }?.let { Text(it, style = ChoomHubTextStyles.Handwritten, color = colors.pink) }
            Spacer(Modifier.height(8.dp))
            AtlasPicker(place?.lat, place?.lon, onPick = { lat, lon -> viewModel.pinAt(index, lat, lon) }, modifier = Modifier.fillMaxWidth().height(320.dp))
            Spacer(Modifier.height(8.dp))
            ChoomHubPrimaryButton("Done", { pinning = null }, Modifier.fillMaxWidth())
        }
    }
    finding?.let { f ->
        FindPanel(
            f,
            searching = searching,
            error = findError,
            onSearch = viewModel::search,
            onLink = viewModel::useLink,
            onDismiss = viewModel::closeFind,
        )
    }
    choices?.let { c -> PlaceChoicesPanel(c, onChoose = viewModel::choose, onPinMyself = { viewModel.choose(null); pinning = c.index }) }
    removing?.let { pid ->
        val photo = meetup.photos.firstOrNull { it.id == pid }
        if (photo == null) {
            removing = null
        } else {
            InkDialog(
                title = "Take this photo out?",
                whisper = "it's gone for both of you",
                message = "The rest stay as they are.",
                confirm = "Keep it",
                onConfirm = { removing = null },
                dismissive = "Take it out",
                onDismissive = { viewModel.removePhoto(pid); removing = null },
                onDismissRequest = { removing = null },
                modifier = Modifier.testTag("photo_remove_confirm"),
            ) { MeetupPolaroid(photo.thumb, 96.dp, angle = -3f, stamp = meetup.stamps[pid]) }
        }
    }
    removingFoodPhoto?.let { key ->
        val (fid, pid) = key.split("/").let { it.first() to it.last() }
        val food = foods.firstOrNull { it.id == fid }
        val photo = food?.photos?.firstOrNull { it.id == pid }
        if (photo == null) {
            removingFoodPhoto = null
        } else {
            InkDialog(
                title = "Take this photo out?",
                whisper = "it's gone for both of you",
                message = "The rest stay as they are.",
                confirm = "Keep it",
                onConfirm = { removingFoodPhoto = null },
                dismissive = "Take it out",
                onDismissive = { viewModel.removeFoodPhoto(fid, pid); removingFoodPhoto = null },
                onDismissRequest = { removingFoodPhoto = null },
                modifier = Modifier.testTag("food_photo_remove_confirm"),
            ) { MeetupPolaroid(photo.thumb, 80.dp, angle = -3f, stamp = food.stamps[pid]) }
        }
    }
    removingFood?.let { fid ->
        val food = foods.firstOrNull { it.id == fid }
        if (food == null) {
            removingFood = null
        } else {
            InkDialog(
                title = "Take ${food.name.ifBlank { "this place" }} out?",
                whisper = "scores, remark and photos go too",
                message = "For both of you.",
                confirm = "Keep it",
                onConfirm = { removingFood = null },
                dismissive = "Take it out",
                onDismissive = { viewModel.removeFood(fid); removingFood = null },
                onDismissRequest = { removingFood = null },
                modifier = Modifier.testTag("food_remove_confirm"),
            ) { GothicMotifArt(GothicMotif.Moth, Modifier.size(64.dp)) }
        }
    }
    if (confirmDelete) {
        InkDialog(
            title = "Take it out of the archive?",
            whisper = "this one can't be undone",
            message = "The date, the photos and everything written on it go, for both of you, and its star leaves the sky.",
            confirm = "Keep it",
            onConfirm = { confirmDelete = false },
            dismissive = "Take it out",
            onDismissive = { confirmDelete = false; viewModel.delete(onBack) },
            onDismissRequest = { confirmDelete = false },
            modifier = Modifier.testTag("meetup_delete_confirm"),
        ) { GothicMotifArt(GothicMotif.Moth, Modifier.size(72.dp)) }
    }
    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(4_000)
            viewModel.clearMessage()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding())
            .padding(16.dp)
            .widthIn(max = 600.dp)
            .testTag("screen_meetup"),
    ) {
        BackRow(onBack, "THE ARCHIVE")
        Text(if (meetup.live) "Logging it now" else meetup.date.long(), style = MaterialTheme.typography.headlineMedium, color = colors.textMain)
        if (meetup.live) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Box(Modifier.size(8.dp).background(colors.tomato, CircleShape))
                Text("  LIVE · ${MeetupRules.duration(meetup.minutesAt(now) ?: 0)} together so far", style = ChoomHubTextStyles.Eyebrow, color = colors.tomato)
            }
        }
        busy?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.candle, modifier = Modifier.padding(top = 6.dp)) }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.pink, modifier = Modifier.padding(top = 6.dp).testTag("meetup_message")) }

        Field("Date", required = true) {
            ValueBox(meetup.date.long(), "CHANGE", Modifier.testTag("meetup_date")) { pickingDate = true }
        }
        Field("Time together") {
            if (meetup.live) {
                ValueBox("${MeetupRules.duration(meetup.minutesAt(now) ?: 0)} · counting", "STOP", Modifier.testTag("meetup_stop")) { viewModel.stopLive() }
                Text("Counts while you're out. Stop it when you part.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint, modifier = Modifier.padding(top = 4.dp))
            } else {
                MinutesField(meetup.minutes, viewModel::typeMinutes)
            }
        }
        Field("Where") {
            val shown = places.ifEmpty { listOf(MeetupPlace("")) }
            val haptics = LocalHapticFeedback.current
            val focusManager = LocalFocusManager.current
            shown.forEachIndexed { index, place ->
                val lifted = draggingPlace == index
                val target = draggingPlace?.let { dragTarget(it, placeDrag, placeHeights, shown.size) }
                val from = draggingPlace
                // The others slide aside to show where it'll land.
                val shift = when {
                    from == null || target == null || lifted -> 0
                    index in (from + 1)..target -> -(placeHeights[from] ?: 0)
                    index in target until from -> placeHeights[from] ?: 0
                    else -> 0
                }
                Box(
                    Modifier.onSizeChanged { placeHeights[index] = it.height }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (lifted) placeDrag else shift.toFloat()
                            if (lifted) { scaleX = 1.02f; scaleY = 1.02f }
                        }
                        .background(if (lifted) colors.surfaceElevated else Color.Transparent, MaterialTheme.shapes.medium),
                ) {
                PlaceRow(
                    index = index,
                    place = place,
                    count = shown.size,
                    active = index == activePlace.coerceIn(0, shown.lastIndex),
                    cover = index == shown.indexOfFirst { it.cover }.coerceAtLeast(0),
                    onActive = { activePlace = index },
                    onCover = { viewModel.setCover(index) },
                    handle = Modifier
                        .pointerInput(index, shown.size) {
                            detectDragGestures(
                                onDragStart = {
                                    // Out of any box first: a box being typed in would keep its
                                    // text while the places swap under it.
                                    focusManager.clearFocus()
                                    draggingPlace = index
                                    placeDrag = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount -> change.consume(); placeDrag += amount.y },
                                onDragEnd = {
                                    val to = dragTarget(index, placeDrag, placeHeights, shown.size)
                                    draggingPlace = null
                                    placeDrag = 0f
                                    if (activePlace == index) activePlace = to
                                    viewModel.movePlace(index, to)
                                },
                                onDragCancel = { draggingPlace = null; placeDrag = 0f },
                            )
                        }
                        .semantics {
                            customActions = listOfNotNull(
                                if (index > 0) CustomAccessibilityAction("Move up") { focusManager.clearFocus(); viewModel.movePlace(index, index - 1); true } else null,
                                if (index < shown.lastIndex) CustomAccessibilityAction("Move down") { focusManager.clearFocus(); viewModel.movePlace(index, index + 1); true } else null,
                            )
                        },
                    onName = { viewModel.setPlaceName(index, it) },
                    onFind = { viewModel.openFind(index) },
                    onHere = {
                        if (viewModel.canFindHere) viewModel.useHere(index) else {
                            locatingFor = index
                            askLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                        }
                    },
                    onPin = { pinning = index },
                    onRemove = { viewModel.removePlace(index) },
                )
                }
            }
            if (shown.size > 1) Text("Drag ⠿ to change the order. ★ is the one the postcard shows.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint)
            if (shown.size < MeetupRules.MAX_PLACES && shown.last().name.isNotBlank()) {
                SmallAction("+ ANOTHER PLACE", "meetup_add_place") { activePlace = shown.size; viewModel.addPlace() }
                Text("Went somewhere after? Add it in order; the date page lists them as your route.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Field("Photos · ${meetup.photos.size} of ${MeetupRules.MAX_PHOTOS}") {
            PhotoGrid(
                meetup.photos,
                meetup.stamps,
                onReorder = viewModel::reorderTo,
                onRemove = { removing = it },
            ) {
                if (meetup.photos.size < MeetupRules.MAX_PHOTOS) {
                    AddTile("◉", "TAKE", "meetup_take") {
                        val uri = CaptureFiles.newCaptureUri(context)
                        pendingCapture = uri.toString()
                        takePhoto.launch(uri)
                    }
                    AddTile("↑", "UPLOAD", "meetup_upload") { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }
            }
            Text(
                if (meetup.photos.size > 1) "Hold a photo and drag it to move it; the first is the cover." else "Every photo gets the polaroid look; the first is the cover.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textFaint,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (meetup.live) Text("Taken with TAKE while it's live: they get the film time stamp.", style = MaterialTheme.typography.bodySmall, color = FilmOrange.copy(alpha = 0.8f), modifier = Modifier.padding(top = 2.dp))
        }
        Field("What we did") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MeetupActivity.entries.forEach { a ->
                    val on = a in meetup.did
                    PillBadge(
                        a.label,
                        Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Checkbox) { viewModel.toggle(a) }.testTag("meetup_did_${a.wire}"),
                        color = if (on) colors.pink else colors.textFaint,
                        showDot = on,
                    )
                }
            }
            if (MeetupActivity.Other in meetup.did) {
                Spacer(Modifier.height(10.dp))
                LinesEditor(
                    lines = extras,
                    placeholder = { if (it == 0) "What else? (karaoke)" else "And?" },
                    tag = "meetup_extra",
                    max = MeetupRules.MAX_EXTRAS,
                    maxLength = MeetupRules.MAX_EXTRA,
                    addLabel = "+ ANOTHER",
                    onChange = viewModel::setExtra,
                    onRemove = viewModel::removeExtra,
                    onAdd = viewModel::addExtra,
                )
            }
        }
        Field("Where we ate") {
            foods.forEachIndexed { i, food ->
                FoodEditor(
                    index = i,
                    food = food,
                    partner = names.partnerName ?: "Them",
                    onName = { viewModel.setFoodName(food.id, it) },
                    onFind = { viewModel.openFindFood(food.id, it) },
                    onRate = { viewModel.rate(food.id, it) },
                    onRemark = { viewModel.setRemark(food.id, it) },
                    onTake = {
                        val uri = CaptureFiles.newCaptureUri(context)
                        photoForFood = food.id
                        pendingFoodCapture = uri.toString()
                        takeFoodPhoto.launch(uri)
                    },
                    onUpload = {
                        photoForFood = food.id
                        pickFood.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onRemovePhoto = { removingFoodPhoto = "${food.id}/$it" },
                    onRemove = { removingFood = food.id },
                )
            }
            if (foods.size < MeetupRules.MAX_FOODS) {
                SmallAction(if (foods.isEmpty()) "+ ADD WHERE WE ATE" else "+ ANOTHER PLACE WE ATE", "food_add") { viewModel.addFood() }
            }
            Text(
                "Rate it out of ten, each of you; the date page shows the average. Separate from the Food tag.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textFaint,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Field("Firsts") {
            LinesEditor(
                lines = firsts,
                placeholder = { if (it == 0) "first time at a rooftop café" else "and another first" },
                tag = "meetup_first",
                max = MeetupRules.MAX_FIRSTS,
                maxLength = MeetupRules.MAX_FIRST,
                addLabel = "+ ANOTHER FIRST",
                onChange = viewModel::setFirst,
                onRemove = viewModel::removeFirst,
                onAdd = viewModel::addFirst,
            )
        }
        Field("Note") {
            var note by rememberSaveable(meetup.id) { mutableStateOf(meetup.note.orEmpty()) }
            ChoomHubTextField(note, { note = it.take(MeetupRules.MAX_NOTE); viewModel.setNote(note) }, label = "Anything to remember", singleLine = false, capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, modifier = Modifier.fillMaxWidth().testTag("meetup_note"))
        }
        Spacer(Modifier.height(18.dp))
        ChoomHubPrimaryButton("Pin it in the archive", { viewModel.pinned(); onBack() }, Modifier.fillMaxWidth().testTag("meetup_done"))
        Text("Only the date is needed. Everything saves as you go, and either of you can change it later.", style = MaterialTheme.typography.bodySmall, color = colors.textFaint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        TextButton({ confirmDelete = true }, Modifier.fillMaxWidth().testTag("meetup_delete")) {
            OneLineText("TAKE IT OUT OF THE ARCHIVE", style = MaterialTheme.typography.labelLarge, color = colors.textFaint)
        }
    }
}

@Composable
private fun Field(label: String, required: Boolean = false, content: @Composable () -> Unit) {
    val colors = ChoomHubTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row {
            Text(label.uppercase(), style = ChoomHubTextStyles.Eyebrow, color = colors.textSecondary)
            Text(if (required) "  REQUIRED" else "  OPTIONAL", style = ChoomHubTextStyles.Eyebrow.copy(fontSize = 9.sp), color = if (required) colors.pink else colors.textFaint)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun ValueBox(text: String, action: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = ChoomHubTheme.colors
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surface)
            .border(1.dp, colors.lavender.copy(alpha = 0.2f), MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.textMain, modifier = Modifier.weight(1f))
        Text(action, style = ChoomHubTextStyles.Eyebrow, color = colors.lavender)
    }
}

/** One place of the day: its name, whether it's on the map, and ways to put it there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceRow(
    index: Int,
    place: MeetupPlace,
    count: Int,
    active: Boolean,
    cover: Boolean,
    onActive: () -> Unit,
    onCover: () -> Unit,
    handle: Modifier,
    onName: (String) -> Unit,
    onFind: () -> Unit,
    onHere: () -> Unit,
    onPin: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = ChoomHubTheme.colors
    var text by rememberSaveable(index) { mutableStateOf(place.name) }
    var focused by remember { mutableStateOf(false) }
    // What's saved only replaces what's in the box while you're not typing in it.
    LaunchedEffect(place.name, focused) { if (!focused && place.name != text) text = place.name }
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("meetup_place_row_$index")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (count > 1) {
                Box(handle.size(width = 24.dp, height = 44.dp).testTag("meetup_place_drag_$index"), contentAlignment = Alignment.Center) {
                    Text("⠿", fontSize = 20.sp, color = colors.textFaint)
                }
                Box(Modifier.size(26.dp).clip(CircleShape).background(CabinetInk.Wine.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                    Text("${index + 1}", style = ChoomHubTextStyles.Eyebrow, color = colors.bone)
                }
                Spacer(Modifier.width(8.dp))
            }
            ChoomHubTextField(
                value = text,
                onValueChange = { text = it.take(MeetupRules.MAX_PLACE); onName(text) },
                label = if (index == 0) "Place" else "Then",
                large = false,
                supportingText = when {
                    place.hasPin -> listOfNotNull("On the map ✓", PlaceRules.shortAddress(place.address, place.name)).joinToString(" · ")
                    place.link != null -> "Maps link saved ✓"
                    else -> "Not on the map yet"
                },
                modifier = Modifier.weight(1f)
                    .onFocusChanged { focused = it.isFocused; if (it.isFocused) onActive() }
                    .testTag(if (index == 0) "meetup_place" else "meetup_place_$index"),
            )
            if (count > 1) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .clickable(role = Role.RadioButton, onClickLabel = "Show this one on the postcard", onClick = onCover)
                        .semantics { selected = cover; contentDescription = if (cover) "Shows on the postcard" else "Show on the postcard" }
                        .testTag("meetup_place_cover_$index"),
                    contentAlignment = Alignment.Center,
                ) { Text(if (cover) "★" else "☆", fontSize = 19.sp, color = if (cover) colors.candle else colors.textFaint) }
                RemoveButton("Remove this place", "meetup_place_remove_$index", size = 36.dp, onClick = onRemove)
            }
        }
        // Ways to put it on the map: only under the one you're working on.
        if (active) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, start = if (count > 1) 58.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ActionChip("FIND ON MAP", if (index == 0) "meetup_find" else "meetup_find_$index", Modifier.weight(1.2f), onFind)
                ActionChip("WE'RE HERE", if (index == 0) "meetup_here" else "meetup_here_$index", Modifier.weight(1f), onHere)
                ActionChip("PIN IT", if (index == 0) "meetup_pin" else "meetup_pin_$index", Modifier.weight(0.8f), onPin)
            }
        } else {
            Text(
                "Edit",
                style = ChoomHubTextStyles.Eyebrow.copy(fontSize = 9.sp),
                color = colors.lavender.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = if (count > 1) 58.dp else 0.dp, top = 2.dp)
                    .clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "Show ways to put it on the map", onClick = onActive)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("meetup_place_more_$index"),
            )
        }
    }
}

/** A small outlined action that shares a row with others, its label shrinking to fit. */
@Composable
internal fun ActionChip(text: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = ChoomHubTheme.colors
    Box(
        modifier.clip(MaterialTheme.shapes.small).border(1.dp, colors.lavender.copy(alpha = 0.3f), MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { OneLineText(text, style = ChoomHubTextStyles.Eyebrow, color = colors.lavender) }
}

/**
 * A few short lines (firsts, your own activities), one field each: a cross takes one out, and
 * there's room to add another until [max].
 */
@Composable
private fun LinesEditor(
    lines: List<String>,
    placeholder: (Int) -> String,
    tag: String,
    max: Int,
    maxLength: Int,
    addLabel: String,
    onChange: (Int, String) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    val colors = ChoomHubTheme.colors
    val shown = lines.ifEmpty { listOf("") }
    shown.forEachIndexed { index, line ->
        var text by rememberSaveable(tag, index) { mutableStateOf(line) }
        var focused by remember { mutableStateOf(false) }
        LaunchedEffect(line, focused) { if (!focused && line != text) text = line }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            ChoomHubTextField(
                text,
                { text = it.take(maxLength); onChange(index, text) },
                label = placeholder(index),
                large = false,
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.testTag(if (index == 0) tag else "${tag}_$index"),
            )
            if (shown.size > 1 || line.isNotBlank()) {
                RemoveButton("Remove", "${tag}_remove_$index") { text = ""; onRemove(index) }
            }
        }
    }
    if (shown.size < max && shown.last().isNotBlank()) SmallAction(addLabel, "${tag}_add", onAdd)
}

/**
 * The photos as polaroids. Hold one and drag it to a new place (the others make room); the
 * small cross in a corner asks before taking that one out. [trailing] (take, upload) comes last.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoGrid(
    photos: List<MeetupPhoto>,
    stamps: Map<String, String>,
    onReorder: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    trailing: @Composable () -> Unit,
) {
    val ids = photos.map { it.id }
    var order by remember(ids) { mutableStateOf(ids) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var grid by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val haptics = LocalHapticFeedback.current
    FlowRow(
        Modifier.onGloballyPositioned { grid = it }.testTag("meetup_photos"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        order.forEachIndexed { i, id ->
            val p = photos.firstOrNull { it.id == id } ?: return@forEachIndexed
            key(id) {
                val lifted = dragging == id
                Box(
                    Modifier
                        // Where it sits in the grid, measured only while it isn't lifted: lifted, the
                        // measurement would include the drag itself and count it twice.
                        .onGloballyPositioned { c -> grid?.let { g -> if (dragging != id && g.isAttached && c.isAttached) bounds[id] = g.localBoundingBoxOf(c) } }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            if (lifted) {
                                translationX = drag.x
                                translationY = drag.y
                                scaleX = 1.1f
                                scaleY = 1.1f
                            }
                        }
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = id
                                    drag = Offset.Zero
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag += amount
                                    val mine = bounds[id] ?: return@detectDragGesturesAfterLongPress
                                    val at = mine.center + drag
                                    val over = order.firstOrNull { other -> other != id && bounds[other]?.contains(at) == true }
                                    if (over != null) {
                                        val target = bounds[over]!!
                                        order = order.toMutableList().apply { remove(id); add(order.indexOf(over), id) }
                                        // It now lives where [over] was: keep it under the finger.
                                        drag -= target.topLeft - mine.topLeft
                                        bounds[id] = target
                                    }
                                },
                                onDragEnd = {
                                    dragging = null
                                    drag = Offset.Zero
                                    onReorder(order)
                                },
                                onDragCancel = {
                                    dragging = null
                                    drag = Offset.Zero
                                    order = ids
                                },
                            )
                        }
                        .testTag("meetup_photo_$i"),
                ) {
                    MeetupPolaroid(p.thumb, 78.dp, angle = if (lifted) 0f else listOf(-4f, 2f, -1f, 3f, -2f, 1.5f)[i % 6], stamp = stamps[id])
                    if (i == 0) Text("COVER", style = ChoomHubTextStyles.Eyebrow.copy(fontSize = 8.sp), color = CabinetInk.Wine, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
                    PhotoCross("meetup_photo_remove_$i", Modifier.align(Alignment.TopEnd)) { onRemove(id) }
                }
            }
        }
        trailing()
    }
}

/** Hours and minutes, typed in (for one from before, or to correct the clock). */
@Composable
private fun MinutesField(minutes: Int?, onChange: (Int?) -> Unit) {
    val colors = ChoomHubTheme.colors
    var h by rememberSaveable { mutableStateOf(minutes?.let { (it / 60).toString() }.orEmpty()) }
    var m by rememberSaveable { mutableStateOf(minutes?.let { (it % 60).toString() }.orEmpty()) }
    // Saved as you type (after a short pause), like the other fields: no button to forget.
    fun push() {
        val hours = h.toIntOrNull()
        val mins = m.toIntOrNull()
        onChange(if (hours == null && mins == null) null else ((hours ?: 0) * 60 + (mins ?: 0).coerceIn(0, 59)))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoomHubTextField(
            h, { h = it.filter(Char::isDigit).take(2); push() }, label = "Hours",
            keyboardType = KeyboardType.Number, onDone = ::push,
            modifier = Modifier.weight(1f).testTag("meetup_hours"),
        )
        ChoomHubTextField(
            m, { m = it.filter(Char::isDigit).take(2); push() }, label = "Minutes",
            keyboardType = KeyboardType.Number, onDone = ::push,
            modifier = Modifier.weight(1f).testTag("meetup_minutes"),
        )
    }
    Text(
        if (minutes != null) "Saved: ${MeetupRules.duration(minutes)}" else "Saves as you type",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textFaint,
        modifier = Modifier.padding(top = 4.dp).testTag("meetup_time_saved"),
    )
}

/** Where a row dragged from [from] by [dy] pixels lands, given each row's height. */
internal fun dragTarget(from: Int, dy: Float, heights: Map<Int, Int>, count: Int): Int {
    var to = from
    var left = dy
    if (dy > 0) {
        while (to < count - 1) {
            val next = (heights[to + 1] ?: break).toFloat()
            if (left > next / 2f) { left -= next; to++ } else break
        }
    } else {
        while (to > 0) {
            val prev = (heights[to - 1] ?: break).toFloat()
            if (-left > prev / 2f) { left += prev; to-- } else break
        }
    }
    return to
}

@Composable
internal fun SmallAction(text: String, tag: String, onClick: () -> Unit) {
    val colors = ChoomHubTheme.colors
    Text(
        text,
        style = ChoomHubTextStyles.Eyebrow,
        color = colors.lavender,
        modifier = Modifier.clip(MaterialTheme.shapes.small).border(1.dp, colors.lavender.copy(alpha = 0.3f), MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick).padding(start = 10.dp, end = 12.dp, top = 7.dp, bottom = 7.dp).testTag(tag),
    )
}

@Composable
internal fun AddTile(icon: String, label: String, tag: String, onClick: () -> Unit) {
    val colors = ChoomHubTheme.colors
    Column(
        Modifier.size(74.dp, 86.dp).clip(MaterialTheme.shapes.small).border(1.dp, colors.lavender.copy(alpha = 0.4f), MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(icon, fontSize = 22.sp, color = colors.lavender)
        Text(label, style = ChoomHubTextStyles.Eyebrow, color = colors.lavender)
    }
}
