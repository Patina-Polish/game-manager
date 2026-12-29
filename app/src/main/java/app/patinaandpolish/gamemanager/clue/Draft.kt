package app.patinaandpolish.gamemanager.clue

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

/**
 * Entering a new suggestion, or correcting the one with this [number]. It keeps no [Draft], as the game may change while
 * one is half entered.
 *
 * @param current what the game's entries tell us now, including any old version.
 */
class Drafting(current: Knowledge, private val number: Int? = null) {
    private val game = current.game

    /** What the other entries tell us, so an old version's own claims don't show up as already known. */
    val known = if (number == null) current else Knowledge(game.without(number))

    /** Where to start from. */
    val start = if (number == null) Draft() else Draft(game.suggestions[number - 1])

    fun check(entered: Draft) = Checked(entered)

    /** What has been [entered] so far, and what follows from it. */
    inner class Checked(entered: Draft) {
        /** Until something is entered, whose turn it is follows any change to the game. */
        val draft = if (entered.suggester == null) entered.suggestedBy(game.nextSuggester) else entered

        /** The cards I may have been shown. */
        val showable = draft.showable(game.hand)

        /** The game with the suggestion saved, or null while something is missing. */
        val saved: Game? = draft.suggestion(game.hand)?.let { if (number == null) game + it else game.with(number, it) }

        /** What is already certain about the picked cards, or null if nothing. */
        val hint: String? = draft.cards.filter { !known.status(it).doubtful }.mapNotNull(known::fact)
            .takeIf { it.isNotEmpty() }?.joinToString(prefix = "Already known: ")

        /** What seems wrong, or null. It may still be saved, since the mistake may be in an earlier entry. */
        val warning: String?
            get() {
                val clash = clash
                return when {
                    clash != null -> "This doesn't fit: $clash"
                    draft.sawOne && draft.cards.size == draft.picks.size && showable.isEmpty() -> "You hold all three cards, so nobody could disprove it."
                    else -> null
                }
            }

        /** Not looked for if the others already contradict each other, as people are told about that anyway. */
        private val clash: String? by lazy {
            if (known.conflict) null else saved?.let { Knowledge(it, unsaved = number ?: it.suggestions.size).contradiction }
        }
    }
}
