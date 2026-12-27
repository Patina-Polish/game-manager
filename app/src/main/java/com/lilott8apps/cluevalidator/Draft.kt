package com.lilott8apps.cluevalidator

import java.io.Serializable

/**
 * A suggestion being entered. Each choice returns a new draft without the answers it rules out; repeating a choice
 * changes nothing.
 *
 * [picks] has one place per category. Until [answered], a null [disprover] means nothing; after that it means nobody.
 */
data class Draft(
    val suggester: Int? = null,
    val picks: List<String?> = listOf(null, null, null),
    val answered: Boolean = false,
    val disprover: Int? = null,
    val shown: String? = null,
) : Serializable {
    constructor(s: Suggestion) : this(s.suggester, s.cards, true, s.disprover, s.shown)

    val cards get() = picks.filterNotNull()

    fun suggestedBy(player: Int) = when (player) {
        suggester -> this
        disprover -> copy(suggester = player, answered = false, disprover = null, shown = null)
        else -> copy(suggester = player, shown = null)
    }

    fun pick(category: Int, card: String) = copy(
        picks = picks.mapIndexed { i, old -> if (i == category) card else old },
        shown = shown.takeIf { it != picks[category] || it == card },
    )

    /** null: nobody did. */
    fun disprovedBy(player: Int?) =
        if (answered && player == disprover) this else copy(answered = true, disprover = player, shown = null)

    fun saw(card: String) = copy(shown = card)

    /** Whether I was shown a card, and so have to say which. */
    val sawOne get() = suggester == ME && disprover != null

    /** The cards I may have been shown: never one from my own [hand]. */
    fun showable(hand: Set<String>): List<String> = if (sawOne) cards - hand else emptyList()

    /** The finished suggestion, or null while something is missing. */
    fun suggestion(hand: Set<String>): Suggestion? =
        if (suggester == null || cards.size < picks.size || !answered || (sawOne && shown !in showable(hand))) null
        else Suggestion(suggester, cards, disprover, shown)

    private companion object { const val serialVersionUID = 1L }
}
