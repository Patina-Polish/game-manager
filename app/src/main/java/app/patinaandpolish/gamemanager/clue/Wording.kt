package app.patinaandpolish.gamemanager.clue

import kotlin.math.roundToInt

// How players, facts and entries are put into words. The screens add colors and symbols.

/** The player at the start of a sentence. */
fun Game.name(player: Int) = if (player == ME) "You" else players[player]

fun Game.has(player: Int, card: String) = "${name(player)} ${if (player == ME) "have" else "has"} $card"

fun Game.lacks(player: Int, card: String) = "${name(player)} ${if (player == ME) "don't" else "doesn't"} have $card"

fun Game.mayHave(player: Int, card: String) = "${name(player)} may have $card"

fun solutionIs(card: String) = "$card is the solution"

fun solutionIsNot(card: String) = "$card isn't the solution"

fun solutionMayBe(card: String) = "$card may be the solution"

/** The reason for anything the rules can't explain. */
const val COUNTED = "No other way of dealing the cards fits all the entries together."

/** The reason for my own deductions. */
const val MARKED = "You marked this yourself."

fun Game.describe(d: Deduction) = when {
    d.place == SOLUTION -> if (d.holds) solutionIs(d.card) else solutionIsNot(d.card)
    d.holds -> has(d.place, d.card)
    else -> lacks(d.place, d.card)
}

/** What is known about something still open: its [chance], and the numbers of the disproofs [pointing] at it. */
fun openReason(chance: Double?, pointing: List<Int> = emptyList()): String = listOfNotNull(
    if (chance == null) "The entries contradict each other, so there are no chances to show." else "That's true in ${share(chance)} of the deals that fit.",
    "It may be the card shown in ${numbers(pointing)}.".takeIf { pointing.isNotEmpty() },
).joinToString(" ")

/** "#1, #2 or #3". */
private fun numbers(entries: List<Int>) = either(entries.map { "#$it" })

/** The contradiction and where to look for the mistake, or null if there is none. */
fun Knowledge.advice(): String? = contradiction?.let {
    val deduced = game.deductions.isNotEmpty()
    val where = if (suspects.isEmpty()) {
        "No single suggestion explains this. Check several, ${if (deduced) "your deductions (in History) " else ""}and your hand (Edit setup in the menu)."
    } else "Check ${either(suspects.map { "#$it" } + listOfNotNull("your deductions".takeIf { deduced }))} in History."
    "$it\n$where"
}

val CardStatus.question get() = question(doubtful)

private fun question(doubtful: Boolean) = if (doubtful) "?" else ""

/** What the grid shows. The holder is circled, so that needs no more than a "?" if in doubt. */
val Mark.symbol: String
    get() = when {
        holds == true -> question(doubtful)
        holds == false -> "✗${question(doubtful)}"
        chance != null -> share(chance)
        else -> "·"
    }

/** The [symbol] for screen readers. */
val Mark.spoken: String
    get() {
        val certainty = if (doubtful) "in doubt" else "certain"
        return when {
            holds == true -> "$certainty, holds it"
            holds == false -> "$certainty, does not hold it"
            chance != null -> "uncertain, ${share(chance)}"
            else -> "unknown"
        }
    }

/** The card and how the grid marks its name, for screen readers, or null if it doesn't. */
fun CardStatus.spoken(card: String): String? = when {
    this is CardStatus.Solution -> if (doubtful) "$card, in doubt, may be the solution" else "$card, solution"
    this is CardStatus.Held && !doubtful -> "$card, not the solution"
    else -> null
}

/** What the grid shows for the chance of an open card being the solution. */
fun solutionSymbol(chance: Double) = if (chance == 0.0) "✗" else share(chance)

/** The [solutionSymbol] for screen readers. */
fun solutionSpoken(chance: Double) = if (chance == 0.0) "can't be the solution" else "${share(chance)} chance of being the solution"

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

val Accusation.verdict get() = if (chance == 1.0) "Certain. Make your accusation!" else "${odds(chance)} likely to be right"

/** How likely the player would be to accuse correctly. Only my own chance is exact. */
fun closeness(player: Int, chance: Double) = when {
    player != ME -> "About ${odds(chance).lowercase()}"
    chance == 1.0 -> "Certain"
    else -> odds(chance)
}
