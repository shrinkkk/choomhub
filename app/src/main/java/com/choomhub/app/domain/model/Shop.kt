package com.choomhub.app.domain.model

import java.time.Instant

/** Something in the points shop: bought with your points, given by your partner. */
data class Reward(val id: String, val name: String, val price: Int, val custom: Boolean = false)

/** What the space has changed about a reward (both of you agreed): new words or price, removed, or added. */
data class RewardChange(val id: String, val name: String?, val price: Int?, val custom: Boolean, val removed: Boolean)

/** A reward someone bought, from owning it to it being done. */
enum class PurchaseState(val key: String) {
    /** Bought, not used yet. */
    Owned("owned"),

    /** Cashed in: the other person's turn. */
    Used("used"),

    /** They did it. */
    Done("done"),

    /** Given back for the points before it was used. */
    Returned("returned"),
    ;

    companion object {
        fun from(key: String?): PurchaseState? = entries.firstOrNull { it.key == key }
    }
}

data class Purchase(
    val id: String,
    val rewardId: String,
    val name: String,
    val price: Int,
    /** True if you bought it (they owe it to you). */
    val byMe: Boolean,
    val at: Instant?,
    val state: PurchaseState,
    val usedAt: Instant? = null,
    val doneAt: Instant? = null,
)

/** A change to the shop that needs the other person to agree. */
enum class ProposalKind(val key: String) {
    Add("add"),

    /** New words, a new price, or both. */
    Edit("edit"),
    Remove("remove"),
    ;

    companion object {
        /** A "price" suggestion (from before rewards could be reworded) is an edit of just the price. */
        fun from(key: String?): ProposalKind? = if (key == "price") Edit else entries.firstOrNull { it.key == key }
    }
}

data class ShopProposal(
    val id: String,
    val kind: ProposalKind,
    /** The reward it's about (null when adding a new one). */
    val rewardId: String?,
    /** The new reward's words, or new words for it (null: unchanged). */
    val name: String?,
    /** The new reward's price, or the new price (null: unchanged). */
    val price: Int?,
    val byMe: Boolean,
    val at: Instant?,
    /** It answers an earlier suggestion with a different offer. */
    val counter: Boolean = false,
)

/** Everything the shop shows. */
data class ShopData(
    val loaded: Boolean = false,
    val changes: List<RewardChange> = emptyList(),
    val proposals: List<ShopProposal> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
)

/** What the shop notification says happened; matches the Worker's ShopKinds. */
enum class ShopPush(val wire: String) {
    Bought("bought"),
    Used("used"),
    Done("done"),
    SuggestAdd("suggest_add"),
    SuggestEdit("suggest_edit"),
    SuggestRemove("suggest_remove"),
    Counter("counter"),
    Agreed("agreed"),
    Declined("declined"),
}

object ShopRules {
    const val MAX_NAME = 60
    const val MIN_PRICE = 1
    const val MAX_PRICE = 500

    /** The shop you start with. Prices can be changed (both of you agree). */
    val DEFAULTS = listOf(
        Reward("selfie", "Selfie on demand, within 10 minutes", 5),
        Reward("voice_song", "Voice note of them singing a song you choose", 12),
        Reward("head_massage", "5-minute head massage at the next meetup", 15),
        Reward("drawing", "A drawing of you by them, any skill level", 25),
        Reward("playlist", "A playlist made for you, 15+ songs", 25),
        Reward("letter", "Handwritten letter, posted or handed over at the next meetup", 40),
        Reward("neck_massage", "15-minute neck/shoulder massage at the next meetup", 45),
        Reward("outfit", "Choose their outfit for the next meetup", 60),
        Reward("framed_snap", "A Memory Lane snap printed and framed", 75),
        Reward("yes_hour", "One hour of “yes” on demand", 80),
        Reward("surprise_gift", "A surprise gift, their choice", 100),
        Reward("your_day", "A full day at the next meetup where you decide everything", 100),
    )

    /** The shop as it stands: the defaults with agreed changes, then added rewards, cheapest first. */
    fun catalogue(changes: List<RewardChange>): List<Reward> {
        val byId = changes.associateBy { it.id }
        val defaults = DEFAULTS.mapNotNull { d ->
            val c = byId[d.id]
            when {
                c == null -> d
                c.removed -> null
                else -> d.copy(name = c.name ?: d.name, price = c.price ?: d.price)
            }
        }
        val defaultIds = DEFAULTS.map { it.id }.toSet()
        val added = changes.filter { it.custom && !it.removed && it.id !in defaultIds && it.name != null && it.price != null }
            .map { Reward(it.id, it.name!!, it.price!!, custom = true) }
        return (defaults + added).sortedWith(compareBy({ it.price }, { it.name }))
    }

    /** How many rewards one of you holds: bought and not yet done (or returned). */
    fun held(purchases: List<Purchase>, byMe: Boolean): Int =
        purchases.count { it.byMe == byMe && (it.state == PurchaseState.Owned || it.state == PurchaseState.Used) }

    /** Points spent on things not returned. */
    fun spent(purchases: List<Purchase>, byMe: Boolean): Int =
        purchases.filter { it.byMe == byMe && it.state != PurchaseState.Returned }.sumOf { it.price }

    /** What you can spend: the points you've received minus what you've bought. */
    fun available(received: Int, purchases: List<Purchase>): Int = received - spent(purchases, byMe = true)

    fun cleanName(input: String): String? = input.tidied().take(MAX_NAME).ifEmpty { null }

    fun parsePrice(input: String): Result<Int> {
        val n = input.trim().toIntOrNull() ?: return Result.failure(IllegalArgumentException("How many points?"))
        if (n < MIN_PRICE || n > MAX_PRICE) return Result.failure(IllegalArgumentException("Between $MIN_PRICE and $MAX_PRICE points."))
        return Result.success(n)
    }

    /**
     * What the shop records once [proposal] is agreed to, given what's already changed about
     * that reward ([current]); null if the suggestion is missing what it needs.
     */
    fun accepted(proposal: ShopProposal, current: RewardChange?): RewardChange? = when (proposal.kind) {
        ProposalKind.Add -> RewardChange(proposal.id, proposal.name ?: return null, proposal.price ?: return null, custom = true, removed = false)
        ProposalKind.Edit -> RewardChange(
            proposal.rewardId ?: return null,
            proposal.name ?: current?.name,
            proposal.price ?: current?.price,
            current?.custom ?: false,
            removed = false,
        )
        ProposalKind.Remove -> RewardChange(proposal.rewardId ?: return null, current?.name, current?.price, current?.custom ?: false, removed = true)
    }

    /**
     * Checks a suggested change to [reward]: new words and price, each only if different (null
     * for unchanged). An error to show, or the change.
     */
    fun edit(reward: Reward, nameInput: String, priceInput: String): Result<Pair<String?, Int?>> {
        val name = cleanName(nameInput) ?: return Result.failure(IllegalArgumentException("What's the reward?"))
        val price = parsePrice(priceInput).getOrElse { return Result.failure(it) }
        if (name == reward.name && price == reward.price) return Result.failure(IllegalArgumentException("Nothing's changed yet."))
        return Result.success(name.takeIf { it != reward.name } to price.takeIf { it != reward.price })
    }

    /** A change waiting on the other person for this reward, if any. */
    fun pendingFor(rewardId: String, proposals: List<ShopProposal>): ShopProposal? =
        proposals.firstOrNull { it.rewardId == rewardId && it.kind != ProposalKind.Add }
}
