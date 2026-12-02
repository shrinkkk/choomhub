package com.choomhub.app.feature.shop

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.choomhub.app.core.designsystem.theme.ChoomHubTheme
import com.choomhub.app.domain.model.PointsRole
import com.choomhub.app.domain.model.ProposalKind
import com.choomhub.app.domain.model.Purchase
import com.choomhub.app.domain.model.PurchaseState
import com.choomhub.app.domain.model.RewardChange
import com.choomhub.app.domain.model.ShopProposal
import com.choomhub.app.domain.model.ShopRules
import com.choomhub.app.ui.screenshotDir
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1400dp-xxhdpi")
class PointsShopScreenTest {
    @get:Rule val rule = createComposeRule()

    private val t = Instant.parse("2026-11-25T12:00:00Z")
    private val log = mutableListOf<String>()
    private var ui by mutableStateOf(ShopUi())

    private fun show(state: ShopUi) {
        ui = state
        rule.setContent {
            ChoomHubTheme {
                Box(Modifier.background(ChoomHubTheme.colors.night)) {
                    PointsShopContent(
                        ui = ui,
                        message = null,
                        contentPadding = PaddingValues(),
                        actions = ShopActions(
                            buy = { log += "buy ${it.id}"; true },
                            use = { log += "use ${it.id}" },
                            giveBack = { log += "give back ${it.id}" },
                            markDone = { log += "done ${it.id}" },
                            suggestReward = { n, p -> log += "suggest $n $p"; null },
                            suggestEdit = { r, n, p -> log += "edit ${r.id} $n $p"; null },
                            counter = { p, n, price -> log += "counter ${p.id} $n $price"; null },
                            suggestRemove = { log += "remove ${it.id}" },
                            accept = { log += "accept ${it.id}" },
                            dismiss = { log += "dismiss ${it.id}" },
                        ),
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun shop(points: Int = 42) = ShopUi(
        loaded = true,
        myRole = PointsRole.GoodBoy,
        partnerName = "Jas",
        myPoints = points,
        partnerPoints = 18,
        catalogue = ShopRules.catalogue(listOf(RewardChange("p1", "Back scratch", 18, custom = true, removed = false))),
        changes = listOf(RewardChange("p1", "Back scratch", 18, custom = true, removed = false)),
        proposals = listOf(
            ShopProposal("p2", ProposalKind.Add, null, "Breakfast in bed", 40, byMe = false, at = t),
            ShopProposal("p3", ProposalKind.Edit, "playlist", null, 20, byMe = true, at = t),
            ShopProposal("p4", ProposalKind.Edit, "selfie", "Two selfies on demand", 8, byMe = false, at = t, counter = true),
        ),
        purchases = listOf(
            Purchase("b1", "head_massage", "5-minute head massage at the next meetup", 15, byMe = true, at = t, state = PurchaseState.Owned),
            Purchase("b2", "selfie", "Selfie on demand, within 10 minutes", 5, byMe = true, at = t, state = PurchaseState.Done),
            Purchase("b3", "letter", "Handwritten letter, posted or handed over at the next meetup", 40, byMe = false, at = t, state = PurchaseState.Used),
        ),
    )

    private fun shot(name: String, node: SemanticsNodeInteraction = rule.onRoot()) {
        rule.waitForIdle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(screenshotDir(), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun buyingAsksFirst() {
        show(shop())
        shot("shop_main")
        // Too expensive.
        rule.onNodeWithTag("buy_your_day").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("buy_head_massage").performScrollTo().performClick()
        shot("shop_buy_dialog", rule.onNode(isDialog()))
        rule.onNodeWithTag("dialog_confirm").performClick()
        assertEquals(listOf("buy head_massage"), log)
        // Then it says so, and can take you to it.
        rule.onNodeWithTag("dialog_bought").assertIsDisplayed()
        shot("shop_bought_dialog", rule.onNode(isDialog()))
        rule.onNodeWithTag("dialog_confirm").performClick()
        rule.onNodeWithTag("use_b1").assertIsDisplayed()
    }

    @Test
    fun suggestionsShowWhoAskedAndCanBeAgreedTo() {
        show(shop())
        rule.onNodeWithTag("proposal_p2").assertIsDisplayed()
        rule.onNodeWithTag("proposal_accept_p2").performClick()
        // My own price suggestion can be taken back, and the reward can't be edited meanwhile.
        rule.onNodeWithTag("pending_playlist").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("proposal_withdraw_p3").performScrollTo().performClick()
        rule.onNodeWithTag("reward_edit_playlist").assertIsNotEnabled()
        // Their counter-offer on the selfie says what they want instead.
        rule.onNodeWithTag("pending_selfie").performScrollTo()
        rule.onNodeWithText("Jas countered with “Two selfies on demand” for 8 points").assertIsDisplayed()
        shot("shop_counter_pending")
        assertEquals(listOf("accept p2", "dismiss p3"), log)
    }

    @Test
    fun theTabsCountWhatEachOfYouHolds() {
        show(shop())
        // Yours: the massage (the selfie's done). Theirs: the letter, waiting on you.
        for (tab in listOf("shop_tab_yours", "shop_tab_theirs")) {
            rule.onNode(hasAnyAncestor(hasTestTag("held_count")) and hasAnyAncestor(hasTestTag(tab)), useUnmergedTree = true).assertTextEquals("1")
        }
        rule.onNodeWithTag("shop_tab_yours").performClick()
        rule.onNodeWithText("RETURN").assertIsDisplayed()
    }

    @Test
    fun yoursAndTheirs() {
        show(shop())
        rule.onNodeWithTag("shop_tab_yours").performClick()
        shot("shop_yours")
        rule.onNodeWithTag("use_b1").performClick()
        rule.onNodeWithTag("dialog_confirm").performClick()
        rule.onNodeWithTag("shop_tab_theirs").performClick()
        shot("shop_theirs")
        rule.onNodeWithTag("done_b3").performClick()
        assertEquals(listOf("use b1", "done b3"), log)
    }
}

/** Dialogs with text fields only settle in Robolectric without size qualifiers. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class PointsShopSuggestTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun suggestingAReward() {
        val log = mutableListOf<String>()
        rule.setContent {
            ChoomHubTheme {
                PointsShopContent(
                    ui = ShopUi(loaded = true, partnerName = "Jas", catalogue = ShopRules.catalogue(emptyList())),
                    message = null,
                    contentPadding = PaddingValues(),
                    actions = ShopActions(suggestReward = { n, p -> log += "$n|$p"; null }),
                )
            }
        }
        rule.onNodeWithTag("shop_suggest").performScrollTo().performClick()
        rule.onNodeWithTag("reward_name_field").performTextInput("Back scratch")
        rule.onNodeWithTag("reward_price_field").performTextInput("18")
        rule.onNodeWithTag("dialog_confirm").performScrollTo().performClick()
        assertEquals(listOf("Back scratch|18"), log)
    }

    @Test
    fun editingShowsTheWordsThePriceAndTakingItOut() {
        val log = mutableListOf<String>()
        rule.setContent {
            ChoomHubTheme {
                PointsShopContent(
                    ui = ShopUi(loaded = true, partnerName = "Jas", catalogue = ShopRules.catalogue(emptyList())),
                    message = null,
                    contentPadding = PaddingValues(),
                    actions = ShopActions(suggestEdit = { r, n, p -> log += "${r.id}|$n|$p"; null }),
                )
            }
        }
        rule.onNodeWithTag("reward_edit_selfie").performScrollTo().performClick()
        rule.onNodeWithTag("reward_name_field").assertTextContains("Selfie on demand, within 10 minutes")
        rule.onNodeWithTag("reward_remove").assertExists()
        captureDialog(rule, "shop_edit_dialog")
        rule.onNodeWithTag("reward_name_field").performTextReplacement("Two selfies on demand")
        rule.onNodeWithTag("reward_price_field").performTextReplacement("8")
        rule.onNodeWithTag("dialog_confirm").performScrollTo().performClick()
        assertEquals(listOf("selfie|Two selfies on demand|8"), log)
    }

    @Test
    fun aCounterOfferStartsFromWhatTheySuggested() {
        val log = mutableListOf<String>()
        val theirs = ShopProposal("p1", ProposalKind.Add, null, "Breakfast in bed", 40, byMe = false, at = null)
        rule.setContent {
            ChoomHubTheme {
                PointsShopContent(
                    ui = ShopUi(loaded = true, partnerName = "Jas", catalogue = ShopRules.catalogue(emptyList()), proposals = listOf(theirs)),
                    message = null,
                    contentPadding = PaddingValues(),
                    actions = ShopActions(counter = { p, n, price -> log += "${p.id}|$n|$price"; null }),
                )
            }
        }
        rule.onNodeWithTag("proposal_counter_p1").performScrollTo().performClick()
        rule.onNodeWithTag("reward_name_field").assertTextContains("Breakfast in bed")
        rule.onNodeWithTag("reward_remove").assertDoesNotExist()
        rule.onNodeWithTag("reward_price_field").performTextReplacement("30")
        captureDialog(rule, "shop_counter_dialog")
        rule.onNodeWithTag("dialog_confirm").performScrollTo().performClick()
        assertEquals(listOf("p1|Breakfast in bed|30"), log)
    }
}

private fun captureDialog(rule: androidx.compose.ui.test.junit4.ComposeContentTestRule, name: String) {
    rule.waitForIdle()
    val bitmap = rule.onNode(isDialog()).captureToImage().asAndroidBitmap()
    File(screenshotDir(), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
