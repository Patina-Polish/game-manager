package com.lilott8apps.cluevalidator

import kotlin.math.roundToInt

// How players, facts and entries are put into words. The screens add colors and symbols.

/** The player at the start of a sentence. */
fun Game.name(player: Int) = if (player == ME) "You" else players[player]

fun Game.has(player: Int, card: String) = "${name(player)} ${if (player == ME) "have" else "has"} $card"

fun Game.lacks(player: Int, card: String) = "${name(player)} ${if (player == ME) "don't" else "doesn't"} have $card"

fun solutionIs(card: String) = "$card is the solution"

val CardStatus.question get() = if (doubtful) "?" else ""

/** What follows about a card, as a sentence, or null if it is still open. */
fun Knowledge.fact(card: String): String? = when (val status = status(card)) {
    is CardStatus.Solution -> solutionIs(card)
    is CardStatus.Held -> if (status.by == ME) "$card is yours" else game.has(status.by, card)
    is CardStatus.Open -> null
}

/** The [fact] for screen readers, which can't see that it is in doubt. */
fun Knowledge.spokenFact(card: String): String? = fact(card)?.let { if (status(card).doubtful) "In doubt: $it" else it }

/** The card's name, tagged with what follows about it. */
fun Knowledge.labelled(card: String): String = when (val status = status(card)) {
    is CardStatus.Solution -> "$card ★${status.question}"
    is CardStatus.Held -> "$card · ${if (status.by == ME) "yours" else game.players[status.by]}${status.question}"
    is CardStatus.Open -> card
}

/** "#3 Ann suggested". */
fun Game.title(entry: Entry) = "#${entry.number} ${name(entry.suggestion.suggester)} suggested"

/** What came of the suggestion. */
fun Game.describe(entry: Entry): String {
    val name = entry.suggestion.disprover?.let(::name)
    fun certainty(doubtful: Boolean) = if (doubtful) "In doubt" else "Certain"
    return when (val outcome = entry.outcome) {
        Outcome.Undisproved -> "Nobody disproved it"
        Outcome.Mine -> "You disproved it"
        is Outcome.Shown -> "${certainty(outcome.doubtful)}: $name showed you ${outcome.card}"
        is Outcome.Maybe -> "Uncertain: $name showed ${either(outcome.cards)}"
        is Outcome.Holds -> listOf(false to outcome.certain, true to outcome.doubtful).filter { it.second.isNotEmpty() }
            .joinToString(". ", "$name disproved it. ") { (doubtful, cards) -> "${certainty(doubtful)}: $name holds ${cards.joinToString(" and ")}" }
        Outcome.Impossible -> "$name disproved it, but cannot hold any of these cards"
    }
}

/** "Passed: You, Ann", or null if nobody did. */
fun Game.passed(s: Suggestion): String? =
    s.passers(players.size).takeIf { it.isNotEmpty() }?.joinToString(prefix = "Passed: ", transform = ::name)

/** Everything about a suggestion, for an explanation that rests on it. */
fun Knowledge.evidence(number: Int): String {
    val entry = entries.first { it.number == number }
    val parts = listOfNotNull("${game.title(entry)} ${entry.suggestion.cards.joinToString()}", game.describe(entry), game.passed(entry.suggestion))
    return parts.joinToString(" ") { "$it." }
}

/** A chance as a percentage: never 0% or 100%, which would look certain. */
fun share(chance: Double) = "${(chance * 100).roundToInt().coerceIn(1, 99)}%"

/** "a", "a or b", "a, b or c". */
fun either(items: List<String>) =
    if (items.size < 2) items.joinToString() else items.dropLast(1).joinToString() + " or " + items.last()

/** Shortest start of each name that no other player shares; [ME] stays whole. */
fun badges(players: List<String>): List<String> = players.mapIndexed { i, name ->
    if (i == ME) name
    else (1..name.length).map(name::take).firstOrNull { start ->
        players.indices.none { it != i && players[it].startsWith(start, ignoreCase = true) }
    } ?: name
}

/** A [share] that may be tiny. */
fun odds(chance: Double) = if (chance < 0.01) "Under 1%" else share(chance)
