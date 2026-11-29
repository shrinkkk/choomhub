package com.choomhub.app.domain.model

/**
 * How the two of you appear in the app.
 *
 * Each person names the *other*: you choose [partnerName] on your phone, and
 * your partner chooses the name that appears for you ([myName]) on theirs.
 * Until the shared space syncs, [myName] is unknown on this device.
 */
data class CoupleNames(
    /** The name you gave your partner. Null until onboarding is done. */
    val partnerName: String?,
    /** The name your partner gave you. Arrives via sync; null until then. */
    val myName: String?,
    /** Which points you receive. Null until one of you has chosen. */
    val myRole: PointsRole? = null,
    /** True when your role follows from your partner's choice, so you don't pick it. */
    val roleChosenByPartner: Boolean = false,
) {
    val needsOnboarding: Boolean get() = partnerName == null || myRole == null
}

/**
 * Good Boy / Good Girl: which points a person *receives*. You can only award
 * points to your partner, so each person has exactly one role and the two
 * roles are always different. Whoever chooses first decides for both.
 */
enum class PointsRole(val label: String) {
    GoodBoy("Good Boy"),
    GoodGirl("Good Girl"),
    ;

    val other: PointsRole get() = if (this == GoodBoy) GoodGirl else GoodBoy
}

/** Validation and normalisation for names typed by either person. */
object NameRules {
    const val MAX_LENGTH = 24

    sealed interface Result {
        data class Valid(val name: String) : Result
        data object Empty : Result
        data object TooLong : Result
    }

    /** Trims and collapses inner whitespace. */
    fun clean(input: String): String = input.tidied()

    fun validate(input: String): Result {
        val cleaned = clean(input)
        return when {
            cleaned.isEmpty() -> Result.Empty
            cleaned.length > MAX_LENGTH -> Result.TooLong
            else -> Result.Valid(cleaned)
        }
    }

    fun messageFor(result: Result): String? = when (result) {
        Result.Empty -> "Give them a name first."
        Result.TooLong -> "Keep it under ${MAX_LENGTH + 1} characters."
        is Result.Valid -> null
    }
}

/** What the two of you call your space: the title on Home. Either of you can change it. */
object SpaceNameRules {
    const val DEFAULT = "ChoomHub"
    const val MAX_LENGTH = 20

    /** The title to show: the name you gave it, or [DEFAULT] until you give it one. */
    fun shown(name: String?): String = name?.tidied()?.take(MAX_LENGTH)?.ifEmpty { null } ?: DEFAULT

    /** What to keep for what was typed: null (back to [DEFAULT]) when it's empty or just the default. */
    fun clean(input: String): String? = input.tidied().take(MAX_LENGTH).ifEmpty { null }?.takeUnless { it == DEFAULT }
}
