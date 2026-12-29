package app.patinaandpolish.gamemanager.clue

import kotlin.random.Random

/** Stands for my hand among the numbers of the suggestions something rests on. */
const val HAND = 0

/** Stands for one of [Game.deductions] there, by index: a negative number. */
fun deduction(index: Int) = -1 - index

/** Why something is so. [why]: the numbers of the suggestions it follows from, counting from 1, [HAND] and any [deduction]. */
class Reason(val text: String, val why: Set<Int>)

/**
 * Everything that follows from my hand, my deductions and some of a game's suggestions, taking them all as right. Weighing what to
 * believe when they contradict each other is up to [Knowledge].
 *
 * Simple rules come first, because they can say why. Counting the deals that remain then finds whatever they miss.
 *
 * @param used the suggestions that count, by number.
 * @param unsaved the number of a suggestion still being entered, which [contradiction] then calls "this guess".
 */
class Proof(private val game: Game, private val used: Map<Int, Suggestion>, private val unsaved: Int?) {
    private val players = game.players.indices
    private val categories = game.cardSet.categories
    private val facts = mutableMapOf<Pair<Int, String>, Fact>()
    private val solutions = mutableMapOf<List<String>, Solved>()

    /** The cards I deduced aren't the solution, and which deduction says so. */
    private val ruledOut =
        game.deductions.withIndex().filter { (_, d) -> d.place == SOLUTION && !d.holds }.associate { (i, d) -> d.card to deduction(i) }

    /** The first reason the rules found why the entries cannot all be right. */
    private var clash: String? = null

    /** The deals that fit, unless the rules already found a clash. */
    private val deals: Deals? by lazy { if (clash != null) null else deals() }

    /** [solution]: cards to take as the solution. */
    private fun deals(solution: List<String> = emptyList()) =
        Deals(
            categories.map { it.second },
            // A hand that fits no even deal can only come from an older save, so don't hold it against the entries.
            handSizes(players.count(), game.firstDealt, game.sizes).filter { it[ME] == game.hand.size },
            categories.flatMap { (_, cards) -> cards.map { card -> card to places(card, cards).filter { it == SOLUTION || card !in solution } } }.toMap(),
            used.values.mapNotNull { s ->
                if (s.disprover == null || s.shown != null) null else s.disprover to s.cards.filter { rule(s.disprover, it) != false }.toSet()
            },
        )

    /** Where the rules allow a card to be. */
    private fun places(card: String, category: List<String>): List<Int> =
        ruledHolder(card)?.let(::listOf)
            ?: (players.filter { rule(it, card) == null } + listOf(SOLUTION).filter { card !in ruledOut && (solutions[category]?.card ?: card) == card })

    /** Why the entries cannot all be right, citing them as #1, #2... where possible, or null. */
    val contradiction: String? by lazy {
        clash ?: "No way of dealing the cards fits all of these entries.".takeIf { !deals!!.any }
    }

    /** The deals, if any fit. */
    private val counted get() = deals?.takeIf { it.any }

    /** Whether the player has the card, or null if it isn't proven. */
    fun holds(player: Int, card: String): Boolean? = rule(player, card) ?: counted?.certain(player, card)

    fun isSolution(card: String) = ruledSolution(card) || counted?.certain(SOLUTION, card) == true

    /** The chance (0..1) that the card is with a player or [SOLUTION], or null if no deal fits. */
    fun chance(place: Int, card: String): Double? = counted?.share(place, card)

    /** The chance (0..1) that these cards are the whole solution, counted exactly, or null if no deal fits. */
    fun solutionChance(cards: List<String>): Double? = counted?.let { deals(cards).total.toDouble() / it.total }

    /** Random deals that fit, as in [Deals.sample], or null if none do. */
    fun sample(count: Int, random: Random): List<Deal>? = counted?.sample(count, random)

    /** Numbers of the disproofs by the player that may have shown the card, and that nothing else explains yet. */
    fun pointingAt(player: Int, card: String): List<Int> =
        if (holds(player, card) != null) emptyList()
        else used.filterValues { s -> s.disprover == player && s.shown == null && card in s.cards && s.cards.none { holds(player, it) == true } }.keys.toList()

    /** Why [holds] says what it does, or null if only counting shows it. */
    fun reason(player: Int, card: String): Reason? = facts[player to card]?.let { Reason(it.reason(), it.why) }

    /** Why the card is the solution, or null if only counting shows it. */
    fun solutionReason(card: String): Reason? = solutions.values.find { it.card == card }?.let { Reason(it.reason, it.why) }

    /** Why the card can't be the solution, if I said so. */
    fun ruledOutReason(card: String): Reason? = ruledOut[card]?.let { Reason(MARKED, setOf(it)) }

    /** What the rules alone say. They still do when the entries contradict each other, and no deal is left to count. */
    fun rule(player: Int, card: String): Boolean? = facts[player to card]?.value

    /** As [rule], for the solution. */
    fun ruledSolution(card: String) = solutions.values.any { it.card == card }

    private fun ruledHolder(card: String): Int? = players.firstOrNull { rule(it, card) == true }

    init {
        game.cardSet.cards.forEach { learn(ME, it, it in game.hand, setOf(HAND)) { if (it in game.hand) "It's in your hand." else "It isn't in your hand." } }
        game.deductions.forEachIndexed { i, (place, card, holds) ->
            val why = setOf(deduction(i))
            if (place != SOLUTION) learn(place, card, holds, why) { MARKED }
            else if (holds) {
                val category = categories.first { card in it.second }.second
                val other = solutions.getOrPut(category) { Solved(card, why, MARKED) }
                if (other.card != card) contradict("$card and ${other.card} can't both be the solution (${cite(why + other.why)}).")
            }
        }
        for ((number, s) in used) {
            for (p in s.passers(players.count())) s.cards.forEach { learn(p, it, false, setOf(number)) { "${game.name(p)} passed on ${called(number)}." } }
            if (s.disprover != null && s.shown != null) {
                learn(s.disprover, s.shown, true, setOf(number)) { "${game.name(s.disprover)} showed it to you in ${called(number)}." }
            }
        }
        do {
            val before = facts.size + solutions.size
            used.forEach { (number, s) -> narrow(number, s) }
            categories.forEach { (title, cards) -> solve(title, cards) }
        } while (facts.size + solutions.size > before)
    }

    private fun learn(player: Int, card: String, value: Boolean, why: Set<Int>, reason: () -> String) {
        val old = facts.putIfAbsent(player to card, Fact(value, why, reason))
        if (old != null) {
            if (old.value != value) {
                val (has, hasNot) = if (value) why to old.why else old.why to why
                contradict("${game.name(player)} must have $card (${cite(has)}), but can't (${cite(hasNot)}).")
            }
        } else if (value) {
            players.filter { it != player }.forEach { learn(it, card, false, why) { "${game.has(player, "it")}." } }
        }
    }

    private fun narrow(number: Int, s: Suggestion) {
        val disprover = s.disprover ?: return
        val (left, out) = s.cards.partition { rule(disprover, it) != false }
        if (left.isEmpty()) {
            val reasons = out.map { "$it (${cite(why(disprover, it))})" }
            contradict("${game.name(disprover)} disproved ${called(number)}, but can't have ${either(reasons)}.")
        }
        if (left.size == 1) {
            learn(disprover, left.single(), true, out.flatMap { why(disprover, it) }.toSet() + number) {
                "${game.name(disprover)} disproved ${called(number)}, but can't have ${either(out)}."
            }
        }
    }

    private fun solve(title: String, category: List<String>) {
        val held = category.filter { ruledHolder(it) != null || it in ruledOut } // even if not known by whom
        val unholdable = category.filter { card -> players.all { rule(it, card) == false } }
        val heldWhy = held.flatMap { card -> ruledHolder(card)?.let { why(it, card) } ?: setOf(ruledOut.getValue(card)) }.toSet()
        fun nobodyWhy(card: String) = players.flatMap { why(it, card) }.toSet()

        if (held.size == category.size) {
            contradict("All the ${title.lowercase()} are in someone's hand (${cite(heldWhy)}), leaving none for the solution.")
        }
        if (unholdable.size > 1) {
            val reasons = unholdable.map { "$it (${cite(nobodyWhy(it))})" }
            contradict("Nobody can have ${either(reasons)}, but only one of them can be the solution.")
        }

        unholdable.firstOrNull { it in ruledOut }?.let {
            contradict("Nobody can have $it (${cite(nobodyWhy(it))}), but it isn't the solution (${cite(setOf(ruledOut.getValue(it)))}).")
        }

        /** The card isn't the solution, so it was dealt to someone. */
        fun deal(card: String, why: Set<Int>) {
            val (able, unable) = players.partition { rule(it, card) != false }
            able.singleOrNull()?.let { p -> learn(p, card, true, why + unable.flatMap { why(it, card) }) { "It isn't the solution, and nobody else can have it." } }
        }
        category.forEach { card -> ruledOut[card]?.let { deal(card, setOf(it)) } }

        val solved = solutions[category]
            ?: unholdable.firstOrNull()?.let { Solved(it, nobodyWhy(it), "Nobody can have it.") }
            ?: (category - held.toSet()).singleOrNull()?.let { Solved(it, heldWhy, "All the other ${title.lowercase()} are in someone's hand.") }
            ?: return
        solutions[category] = solved
        val (found, foundWhy) = solved
        players.forEach { learn(it, found, false, foundWhy) { "It's the solution." } }
        (category - found).forEach { deal(it, foundWhy) }
    }

    private fun why(player: Int, card: String) = facts[player to card]?.why.orEmpty()

    private fun called(number: Int) = if (number == unsaved) "this guess" else "#$number"

    private fun cite(why: Set<Int>) =
        (why.filter { it > HAND }.sorted().map(::called) + listOfNotNull(
            "your hand".takeIf { HAND in why },
            when (why.count { it < HAND }) { 0 -> null; 1 -> "your deduction"; else -> "your deductions" },
        )).joinToString()

    private fun contradict(text: String) {
        if (clash == null) clash = text
    }

    /** [why]: as in [Reason]. */
    private class Fact(val value: Boolean, val why: Set<Int>, val reason: () -> String)

    /** [why]: as in [Reason]. */
    private data class Solved(val card: String, val why: Set<Int>, val reason: String)
}
