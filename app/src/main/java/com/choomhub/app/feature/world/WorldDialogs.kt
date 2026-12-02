package com.choomhub.app.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.choomhub.app.core.designsystem.component.ChoomHubSecondaryButton
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.choomhub.app.core.designsystem.component.InkDialog
import com.choomhub.app.core.designsystem.component.InkMenu
import com.choomhub.app.core.designsystem.component.InkMenuOption
import com.choomhub.app.core.designsystem.component.InkNameDialog
import com.choomhub.app.core.designsystem.illustration.GothicMotif
import com.choomhub.app.core.designsystem.illustration.GothicMotifArt
import com.choomhub.app.domain.model.SnapRules
import com.choomhub.app.feature.home.meetup.CatExpression
import com.choomhub.app.feature.home.meetup.CatFace

/** Every pop-up on Our World: the long-press menus, naming, and the confirmations before anything is lost. */
@Composable
internal fun WorldDialogs(
    dialog: WorldDialog?,
    collections: List<CollectionUi>,
    viewModel: MemoryLaneViewModel,
    onDismiss: () -> Unit,
    open: (WorldDialog) -> Unit,
) {
    when (dialog) {
        null -> Unit
        WorldDialog.New -> InkNameDialog(
            title = "New collection",
            initial = "",
            confirm = "Make it",
            maxLength = SnapRules.MAX_COLLECTION_NAME,
            label = "Collection name",
            onConfirm = { name ->
                viewModel.create(name)
                onDismiss()
            },
            onDismissRequest = onDismiss,
            modifier = Modifier.testTag("collection_new_dialog"),
        ) { GothicMotifArt(GothicMotif.SkeletonKey, Modifier.size(80.dp)) }

        is WorldDialog.CollectionMenu -> {
            val c = collections.firstOrNull { it.id == dialog.id } ?: return
            val partner = viewModel.partnerName.collectAsStateWithLifecycle().value
            InkMenu(
                title = c.name,
                whisper = when (c.deleteAskedByMe) {
                    true -> "you asked to delete it; waiting for $partner"
                    false -> "$partner wants to delete it"
                    null -> null
                },
                // Rename, then moving it, then deleting it (or answering an ask), then the cover choice.
                options = listOf(InkMenuOption("Rename", "collection_rename") { open(WorldDialog.Rename(c.id)) }),
                onDismissRequest = onDismiss,
                modifier = Modifier.testTag("collection_menu"),
                extra = {
                    val place = collections.indexOfFirst { it.id == c.id }
                    // Only the moves there's room for: the top one can't go up, the bottom one down.
                    if (collections.size > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ChoomHubTheme.spacing.sm)) {
                            if (place > 0) {
                                ChoomHubSecondaryButton("↑ Move up", { viewModel.move(c.id, up = true) }, Modifier.weight(1f).testTag("collection_move_up"))
                            }
                            if (place < collections.lastIndex) {
                                ChoomHubSecondaryButton("↓ Move down", { viewModel.move(c.id, up = false) }, Modifier.weight(1f).testTag("collection_move_down"))
                            }
                        }
                    }
                    val wide = Modifier.fillMaxWidth()
                    when (c.deleteAskedByMe) {
                        null -> ChoomHubSecondaryButton("Delete", { open(WorldDialog.ConfirmDelete(c.id)) }, wide.testTag("collection_delete"))
                        true -> ChoomHubSecondaryButton(
                            "Don't delete it after all",
                            {
                                viewModel.takeBackDelete(c)
                                onDismiss()
                            },
                            wide.testTag("collection_delete_take_back"),
                        )
                        false -> {
                            ChoomHubSecondaryButton("Agree to delete it", { open(WorldDialog.ConfirmDelete(c.id)) }, wide.testTag("collection_delete_agree"))
                            ChoomHubSecondaryButton(
                                "Keep it",
                                {
                                    viewModel.answerDelete(c, agree = false)
                                    onDismiss()
                                },
                                wide.testTag("collection_delete_decline"),
                            )
                        }
                    }
                    CollectionCheckRow(
                        "Keep the latest photo as the cover",
                        checked = c.latestCover,
                        locked = false,
                        tag = "collection_latest_cover",
                        singleLine = false,
                        onChange = { viewModel.setLatestCover(c, it) },
                    )
                },
            ) { GothicMotifArt(GothicMotif.Candle, Modifier.size(80.dp)) }
        }

        is WorldDialog.Rename -> {
            val c = collections.firstOrNull { it.id == dialog.id } ?: return
            InkNameDialog(
                title = "Rename it",
                initial = c.name,
                confirm = "Save",
                maxLength = SnapRules.MAX_COLLECTION_NAME,
                label = "Collection name",
                onConfirm = { name ->
                    viewModel.rename(c.id, name)
                    onDismiss()
                },
                onDismissRequest = onDismiss,
                modifier = Modifier.testTag("collection_rename_dialog"),
            ) { GothicMotifArt(GothicMotif.SkeletonKey, Modifier.size(80.dp)) }
        }

        is WorldDialog.ConfirmDelete -> {
            val c = collections.firstOrNull { it.id == dialog.id } ?: return
            val partner = viewModel.partnerName.collectAsStateWithLifecycle().value
            // It takes both of you: asking first, then the other one agreeing.
            val agreeing = c.deleteAskedByMe == false
            InkDialog(
                title = if (agreeing) "Delete “${c.name}”?" else "Ask to delete “${c.name}”?",
                whisper = "this one can't be undone",
                message = if (agreeing) {
                    deleteCollectionMessage(viewModel.deletion(c))
                } else {
                    "It's only deleted once $partner agrees. " + deleteCollectionMessage(viewModel.deletion(c))
                },
                confirm = "Keep it",
                onConfirm = onDismiss,
                dismissive = if (agreeing) "Delete collection" else "Ask $partner",
                onDismissive = {
                    if (agreeing) viewModel.answerDelete(c, agree = true) else viewModel.askToDelete(c)
                    onDismiss()
                },
                onDismissRequest = onDismiss,
                modifier = Modifier.testTag("collection_delete_confirm"),
            ) { CatFace(CatExpression.Crying, Modifier.size(96.dp)) }
        }

        is WorldDialog.SnapMenu -> {
            val c = collections.firstOrNull { it.id == dialog.collectionId } ?: return
            val snap = c.snaps.firstOrNull { it.id == dialog.snapId } ?: return
            val partner = viewModel.partnerName.collectAsStateWithLifecycle().value
            SnapCollectionsPanel(
                snap = snap,
                isCover = c.cover?.id == snap.id,
                collections = collections,
                initial = dialog.chosen?.toSet() ?: snap.collections.toSet(),
                partner = partner,
                onMakeCover = {
                    viewModel.setCover(c.id, snap.id)
                    onDismiss()
                },
                onCreate = viewModel::create,
                onDone = { chosen ->
                    if (viewModel.deletesForGood(snap, chosen)) {
                        open(WorldDialog.ConfirmRemove(c.id, snap.id, chosen.toList()))
                    } else {
                        viewModel.keepIn(snap, chosen)
                        onDismiss()
                    }
                },
                onDismiss = onDismiss,
            )
        }

        is WorldDialog.ConfirmRemove -> {
            val c = collections.firstOrNull { it.id == dialog.collectionId } ?: return
            val snap = c.snaps.firstOrNull { it.id == dialog.snapId } ?: return
            InkDialog(
                title = "Delete it for good?",
                whisper = "this one can't be undone",
                message = "It won't be in any collection, so it will be deleted from everywhere, for both of you.",
                confirm = "Keep it",
                // Back to the list, ticks as they were.
                onConfirm = { open(WorldDialog.SnapMenu(c.id, snap.id, dialog.chosen)) },
                dismissive = "Delete for good",
                onDismissive = {
                    viewModel.keepIn(snap, dialog.chosen.toSet())
                    onDismiss()
                },
                onDismissRequest = onDismiss,
                modifier = Modifier.testTag("snap_remove_confirm"),
            ) { CatFace(CatExpression.Crying, Modifier.size(96.dp)) }
        }
    }
}

internal fun deleteCollectionMessage(d: CollectionDeletion): String {
    fun snaps(n: Int) = if (n == 1) "1 snap" else "$n snaps"
    val parts = buildList {
        if (d.goneForGood > 0) add("${snaps(d.goneForGood)} only in this collection will be deleted for good, for both of you.")
        if (d.stayElsewhere > 0) add("${snaps(d.stayElsewhere)} also in other collections will stay there.")
        if (d.stayCurrent > 0) add("The newest snap stays on Home until a newer one replaces it.")
    }
    return parts.ifEmpty { listOf("It's empty, so nothing else is lost.") }.joinToString(" ")
}
