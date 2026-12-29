package app.patinaandpolish.gamemanager.clue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import kotlin.random.Random

class KnowledgeTest {
    private val ann = 1
    private val bob = 2
    private val cat = 3
    private val cards = listOf("Chef White", "Rope", "Library")

    private fun game(vararg s: Suggestion, hand: Set<String> = setOf("Study")) =
        Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob", "Cat"), hand, s.toList())

    private fun Knowledge.holds(player: Int, card: String) = mark(player, card).holds
    private fun Knowledge.chance(player: Int, card: String) = mark(player, card).chance
    private fun Knowledge.isDoubtful(player: Int, card: String) = mark(player, card).doubtful
    private fun Knowledge.solutionChance(card: String) = (status(card) as? CardStatus.Open)?.chance

    private fun solution(k: Knowledge) =
        CardSet.CLASSIC.categories.flatMap { it.second }.filter { k.status(it) is CardStatus.Solution }.toSet()

    @Test fun cardSetsAreComplete() = CardSet.entries.forEach { set ->
        assertEquals(listOf(6, 6, 9), set.categories.map { it.second.size })
        assertEquals(21, set.categories.flatMap { it.second }.toSet().size)
    }

    @Test fun cardShownToMeIsCertain() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope")))
        assertEquals(true, k.holds(bob, "Rope"))
        assertEquals(false, k.holds(cat, "Rope"))
        assertNull(k.holds(bob, "Library"))
        assertNull(k.chance(bob, "Library"))
        cards.forEach { assertEquals(false, k.holds(ann, it)) } // Ann passed
    }

    @Test fun someoneElsesDisproofIsUncertainAndNarrows() {
        val s = Suggestion(ann, cards, bob)
        val three = Knowledge(game(s))
        assertNull(three.holds(bob, "Rope"))
        assertEquals(Outcome.Maybe(cards), three.entries.single().outcome)

        val two = Knowledge(game(s, hand = setOf("Library")))
        assertEquals(Outcome.Maybe(listOf("Chef White", "Rope")), two.entries.single().outcome)
        assertTrue(two.chance(bob, "Rope")!! > three.chance(bob, "Rope")!!)

        val one = Knowledge(game(s, hand = setOf("Library", "Rope")))
        assertEquals(true, one.holds(bob, "Chef White"))
        assertNull(one.chance(bob, "Chef White"))
        assertEquals(Outcome.Holds(listOf("Chef White"), emptyList()), one.entries.single().outcome)
    }

    @Test fun laterFactNarrowsEarlierDisproof() {
        val k = Knowledge(
            game(
                Suggestion(ann, cards, bob),
                Suggestion(ME, listOf("Mayor Green", "Rope", "Library"), cat, "Rope"), // Bob passed
            )
        )
        assertEquals(true, k.holds(bob, "Chef White"))
    }

    @Test fun disproofByKnownHolderAddsNothing() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, cards, bob)))
        assertNull(k.chance(bob, "Library"))
    }

    /** Expected values come from a separate simulation of 400,000 random deals each. */
    @Test fun chanceClimbsAsEvidenceBuildsUp() {
        val hand = setOf("Professor Plum", "Wrench", "Study", "Library", "Billiard Room")
        val evidence = listOf(
            Suggestion(ann, listOf("Miss Scarlett", "Candlestick", "Hall"), bob),
            Suggestion(ann, listOf("Miss Scarlett", "Dagger", "Lounge"), bob),
            Suggestion(ann, listOf("Miss Scarlett", "Lead Pipe", "Dining Room"), bob),
        )
        listOf(0.406, 0.628, 0.846).forEachIndexed { i, expected ->
            val k = Knowledge(game(*evidence.take(i + 1).toTypedArray(), hand = hand).copy(firstDealt = ME))
            assertEquals(expected, k.chance(bob, "Miss Scarlett")!!, 0.005)
            assertNull(k.chance(bob, "Kitchen")) // nothing points at it
            assertNull(k.chance(cat, "Miss Scarlett"))
        }
    }

    @Test fun handSizesFollowTheFirstCardDealt() {
        assertEquals(listOf(listOf(6, 6, 6)), handSizes(3, null))
        assertEquals(listOf(listOf(4, 5, 5, 4)), handSizes(4, 1))
        assertEquals(listOf(listOf(4, 4, 3, 3, 4)), handSizes(5, 4)) // wraps around the table
        assertEquals(4, handSizes(4, null).size)
    }

    private val sixPlayers = Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob", "Cat", "Dan", "Eve"), setOf("Study", "Library", "Hall"))
    private fun annShows(card: String, i: Int) = Suggestion(ME, listOf(CardSet.CLASSIC.suspects[i], CardSet.CLASSIC.weapons[i], card), ann, card)

    @Test fun aFullHandRulesOutEverythingElse() {
        val shown = listOf("Kitchen", "Lounge", "Ballroom").mapIndexed { i, card -> annShows(card, i) }
        val k = Knowledge(sixPlayers.copy(suggestions = shown))
        assertEquals(false, k.holds(ann, "Rope"))
        assertNull(Knowledge(sixPlayers.copy(suggestions = shown.take(2))).holds(ann, "Rope"))

        // A fourth card can't fit in her hand of three.
        val tooMany = Knowledge(sixPlayers.copy(suggestions = shown + annShows("Conservatory", 3)))
        assertEquals("No way of dealing the cards fits all of these entries.", tooMany.contradiction)
        assertEquals(listOf(1, 2, 3, 4), tooMany.suspects)
    }

    @Test fun chancesIgnoreSuspects() {
        val evidence = Suggestion(ann, listOf("Miss Scarlett", "Dagger", "Hall"), bob)
        val clash = arrayOf(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))
        val k = Knowledge(game(evidence, *clash))
        assertEquals(listOf(2, 3), k.suspects)
        assertEquals(Knowledge(game(evidence)).chance(bob, "Dagger")!!, k.chance(bob, "Dagger")!!, 1e-9)
    }

    @Test fun entriesReadEachSuggestion() {
        val k = Knowledge(
            game(
                Suggestion(ME, cards, bob, "Rope"),
                Suggestion(ann, listOf("Mayor Green", "Dagger", "Study"), ME),
                Suggestion(bob, listOf("Mayor Green", "Dagger", "Hall"), null),
                Suggestion(ME, cards, cat, "Rope"),
            )
        )
        assertEquals(listOf(1, 2, 3, 4), k.entries.map { it.number })
        assertEquals(listOf(1, 4), k.entries.filter { it.suspect }.map { it.number })
        assertEquals(
            listOf(Outcome.Shown("Rope", true), Outcome.Mine, Outcome.Undisproved, Outcome.Shown("Rope", true)),
            k.entries.map { it.outcome },
        )
        val impossible = Knowledge(game(Suggestion(ann, cards, bob), hand = cards.toSet()))
        assertEquals(Outcome.Impossible, impossible.entries.single().outcome)
    }

    @Test fun suggestionsAreChangedByNumber() {
        val a = Suggestion(ME, cards, bob, "Rope")
        val b = Suggestion(ann, cards, null)
        val g = game(a, b)
        assertEquals(listOf(b), g.without(1).suggestions)
        assertEquals(listOf(a, a), g.with(2, a).suggestions)
        assertEquals(listOf(a, b, a), g.plus(a).suggestions)
    }

    @Test fun passersWrapAroundTheTable() {
        assertEquals(listOf(cat, ME), Suggestion(bob, cards, ann).passers(4))
        assertEquals(listOf(cat, ME, ann), Suggestion(bob, cards, null).passers(4))
    }

    @Test fun undisprovedSuggestionSolvesOnlyCardsTheSuggesterCannotHold() {
        assertEquals(cards.toSet(), solution(Knowledge(game(Suggestion(ME, cards, null)))))
        // Ann may have named her own cards.
        assertTrue(solution(Knowledge(game(Suggestion(ann, cards, null)))).isEmpty())
    }

    @Test fun lastCardInCategoryIsTheSolution() {
        val k = Knowledge(game(hand = CardSet.CLASSIC.weapons.toSet() - "Rope"))
        assertEquals(setOf("Rope"), solution(k))
        assertEquals(false, k.holds(ann, "Rope"))
    }

    @Test fun everyCardIsSolutionHeldOrOpen() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, listOf("Mayor Green", "Dagger", "Hall"), cat)))
        assertEquals(CardStatus.Held(ME, false), k.status("Study"))
        assertEquals(CardStatus.Held(bob, false), k.status("Rope"))
        assertTrue(k.status("Dagger") is CardStatus.Open) // Cat may have shown it
        assertTrue(k.status("Kitchen") is CardStatus.Open)
        assertEquals(CardStatus.Solution(false), Knowledge(game(Suggestion(ME, cards, null))).status("Rope"))
    }

    @Test fun onlyFactsRestingOnASuspectAreInDoubt() {
        val narrowed = Suggestion(ann, cards, bob) // only Chef White is left for Bob, thanks to #2
        val catShowed = Suggestion(ME, listOf("Mayor Green", "Rope", "Library"), cat, "Rope")
        val annShowed = Suggestion(ME, listOf("Miss Scarlett", "Rope", "Hall"), ann, "Rope")
        val unrelated = Suggestion(ME, listOf("Miss Scarlett", "Dagger", "Hall"), ann, "Dagger")
        val k = Knowledge(game(narrowed, catShowed, annShowed, unrelated))
        assertEquals(listOf(2, 3), k.suspects)

        assertEquals(CardStatus.Held(bob, true), k.status("Chef White"))
        assertEquals(CardStatus.Held(cat, true), k.status("Rope"))
        assertTrue(k.isDoubtful(bob, "Rope"))
        assertEquals(CardStatus.Held(ann, false), k.status("Dagger"))
        assertFalse(k.isDoubtful(bob, "Dagger"))
        assertEquals(CardStatus.Held(ME, false), k.status("Study"))
        assertFalse(k.isDoubtful(bob, "Kitchen")) // nothing is claimed about it

        val fixed = Knowledge(game(narrowed, catShowed, unrelated))
        assertEquals(CardStatus.Held(bob, false), fixed.status("Chef White"))
        // It was in doubt, so settling it is news; I was shown the Rope.
        assertEquals(listOf("Bob has Chef White"), fixed.deducedSince(k))
    }

    @Test fun solutionCanBeInDoubt() {
        val k = Knowledge(game(Suggestion(ME, cards, null), Suggestion(ME, listOf("Miss Scarlett", "Rope", "Hall"), ann, "Rope")))
        assertEquals(CardStatus.Solution(true), k.status("Rope"))
    }

    @Test fun withoutASingleSuspectOnlyMyHandIsSettled() {
        val others = listOf("Mayor Green", "Dagger", "Hall")
        val k = Knowledge(
            game(
                Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"),
                Suggestion(ME, others, bob, "Dagger"), Suggestion(ME, others, cat, "Dagger"),
            )
        )
        assertTrue(k.suspects.isEmpty())
        assertEquals(CardStatus.Held(bob, true), k.status("Rope"))
        assertEquals(CardStatus.Held(bob, true), k.status("Dagger"))
        assertEquals(CardStatus.Held(ME, false), k.status("Study"))
    }

    @Test fun newDeductionsAreReportedOnce() {
        val before = Knowledge(game(hand = setOf("Library", "Rope")))
        val s = Suggestion(ann, cards, bob)
        val after = Knowledge(game(s, hand = setOf("Library", "Rope")))
        assertEquals(listOf("Bob has Chef White"), after.deducedSince(before))
        assertTrue(after.deducedSince(after).isEmpty())

        val hand = setOf("Library")
        // I saw the card myself, so there is nothing to announce.
        assertTrue(Knowledge(game(Suggestion(ME, cards, bob, "Rope"), hand = hand)).deducedSince(Knowledge(game(hand = hand))).isEmpty())
        assertEquals(
            listOf("Chef White is the solution", "Rope is the solution"),
            Knowledge(game(Suggestion(ME, cards, null), hand = hand)).deducedSince(Knowledge(game(hand = hand))),
        )
        // Nothing worked out from contradictory entries is worth announcing.
        assertTrue(Knowledge(game(s, hand = cards.toSet())).deducedSince(before).isEmpty())
    }

    @Test fun contradictionsAreFlagged() {
        assertFalse(Knowledge(game(Suggestion(ann, cards, bob))).conflict)
        assertTrue(Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))).conflict)
        assertTrue(Knowledge(game(Suggestion(ann, cards, bob), hand = cards.toSet())).conflict)
    }

    @Test fun contradictionNamesTheCardsAndEntries() {
        val shown = Suggestion(ME, listOf("Mayor Green", "Wrench", "Hall"), ann, "Wrench")
        val passed = Suggestion(ME, cards, cat, "Library")
        val alsoPassed = Suggestion(ann, listOf("Miss Scarlett", "Dagger", "Kitchen"), cat)
        val impossible = Suggestion(ann, listOf("Chef White", "Wrench", "Kitchen"), bob)
        val fine = Suggestion(bob, listOf("Miss Scarlett", "Dagger", "Ballroom"), cat)

        val k = Knowledge(game(shown, passed, alsoPassed, impossible, fine))
        assertEquals("Bob disproved #4, but can't have Chef White (#2), Wrench (#1) or Kitchen (#3).", k.contradiction)
        assertEquals(listOf(1, 2, 3, 4), k.suspects) // #5 has nothing to do with it

        val fixed = Knowledge(game(shown, passed.copy(disprover = bob), alsoPassed, impossible, fine))
        assertNull(fixed.contradiction)
        assertTrue(fixed.suspects.isEmpty())
    }

    @Test fun contradictionExplainsOtherClashes() {
        assertEquals(
            "Bob must have Rope (#1), but can't (#2).",
            Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))).contradiction,
        )
        assertEquals(
            "You must have Rope (your hand), but can't (#1).",
            Knowledge(game(Suggestion(cat, cards, ann), hand = setOf("Rope"))).contradiction,
        )
        assertEquals(
            "Bob disproved #1, but can't have Chef White (your hand), Rope (your hand) or Library (your hand).",
            Knowledge(game(Suggestion(ann, cards, bob), hand = cards.toSet())).contradiction,
        )
        assertEquals(
            "All the weapons are in someone's hand (your hand), leaving none for the solution.",
            Knowledge(game(hand = CardSet.CLASSIC.weapons.toSet())).contradiction,
        )
        assertEquals(
            "Nobody can have Chef White (#1, your hand) or Mayor Green (#2, your hand), but only one of them can be the solution.",
            Knowledge(game(Suggestion(ME, cards, null), Suggestion(ME, listOf("Mayor Green", "Rope", "Library"), null))).contradiction,
        )
    }

    @Test fun gameSurvivesSaving() {
        val g = game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, cards, null))
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(g) }.toByteArray()
        assertEquals(g, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }

    /** A random game played honestly, with who really has each card. */
    private fun playRandomGame(random: Random, playerCount: Int, turns: Int): Pair<Game, List<Set<String>>> {
        val set = CardSet.CLASSIC
        val solution = set.categories.map { it.second.random(random) }
        val first = random.nextInt(playerCount)
        val hands = List(playerCount) { mutableSetOf<String>() }
        (set.categories.flatMap { it.second } - solution.toSet()).shuffled(random).forEachIndexed { i, card -> hands[(first + i) % playerCount] += card }
        val suggestions = List(turns) { turn ->
            val from = turn % playerCount
            val named = set.categories.map { it.second.random(random) }
            val disprover = (1 until playerCount).map { (from + it) % playerCount }.firstOrNull { p -> named.any { it in hands[p] } }
            val shown = if (from == ME && disprover != null) named.filter { it in hands[disprover] }.random(random) else null
            Suggestion(from, named, disprover, shown)
        }
        val names = listOf("Me", "Ann", "Bob", "Cat", "Dan", "Eve").take(playerCount)
        return Game(set, names, hands[ME], suggestions, first.takeIf { random.nextBoolean() }) to hands
    }

    /** Bob's only card is the Rope, so counting proves he has nothing else. That can't depend on an unrelated mistake. */
    @Test fun provenFactsSurviveAnUnrelatedContradiction() {
        val rope = Suggestion(ME, cards, bob, "Rope")
        val wrong = Suggestion(ann, listOf("Mayor Green", "Dagger", "Study"), null) // the Study is mine
        val k = Knowledge(game(wrong, rope).copy(sizes = listOf(1, 8, 1, 8)))
        assertEquals(listOf(1), k.suspects)
        assertEquals(Mark(false), k.mark(bob, "Kitchen"))
        assertEquals("Bob doesn't have Kitchen", k.explain(bob, "Kitchen").verdict)
        assertEquals(listOf(2), k.explain(bob, "Rope").entries) // numbered as people see it, though #1 is left out
        assertFalse(k.explain(bob, "Rope").doubtful)
    }

    @Test fun everyAnswerAboutACardAgrees() {
        val random = Random(5)
        var conflicts = 0
        repeat(60) { round ->
            val (honest, _) = playRandomGame(random, playerCount = 3 + round % 4, turns = 3 + random.nextInt(12))
            // Half of them get a mistake: someone else disproved a suggestion.
            val number = 1 + random.nextInt(honest.suggestions.size)
            val s = honest.suggestions[number - 1]
            val other = honest.players.indices.filter { it != s.suggester && it != s.disprover }.random(random)
            val k = Knowledge(if (round % 2 == 0) honest else honest.with(number, s.copy(disprover = other)))
            if (k.conflict) conflicts++
            for (card in honest.cardSet.cards) {
                val marks = honest.players.indices.map { k.mark(it, card) }
                val status = k.status(card)
                assertEquals((status as? CardStatus.Held)?.by, marks.indexOfFirst { it.holds == true }.takeIf { it >= 0 })
                if (status is CardStatus.Held) assertEquals(status.doubtful, marks[status.by].doubtful)
                if (status is CardStatus.Open) assertTrue("$card ${status.chance}", status.chance!! < 1)
                assertEquals(status.doubtful, k.explainSolution(card).doubtful)
                marks.forEachIndexed { player, mark ->
                    val why = k.explain(player, card)
                    assertEquals(mark.doubtful, why.doubtful)
                    assertEquals(mark.holds == null, " may have " in why.verdict)
                    mark.chance?.let {
                        assertTrue(mark.holds == null && it > 0 && it < 1)
                        assertTrue(why.reason, share(it) in why.reason && why.entries.isNotEmpty())
                    }
                }
            }
        }
        assertTrue("$conflicts", conflicts > 5)
    }

    @Test fun unsavedSuggestionIsNotCalledByNumber() {
        val new = game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))
        assertEquals("Bob must have Rope (#1), but can't (this guess).", Knowledge(new, unsaved = 2).contradiction)
        val disproof = game(Suggestion(ann, cards, bob), hand = cards.toSet())
        assertTrue(Knowledge(disproof, unsaved = 1).contradiction!!.startsWith("Bob disproved this guess, but"))
    }

    @Test fun neverContradictsAnHonestGame() {
        val random = Random(11)
        repeat(60) { round ->
            val (game, hands) = playRandomGame(random, playerCount = 2 + round % 5, turns = random.nextInt(30))
            val k = Knowledge(game)
            assertNull(k.contradiction)
            for (card in game.cardSet.categories.flatMap { it.second }) {
                hands.forEachIndexed { p, hand -> k.holds(p, card)?.let { assertEquals(card in hand, it) } }
                if (k.status(card) is CardStatus.Solution) assertTrue(hands.none { card in it })
            }
        }
    }

    @Test fun solutionChancesShareOutEachCategory() {
        val start = Knowledge(game(hand = setOf("Rope", "Hall", "Study", "Library")))
        assertEquals(1.0 / 5, start.solutionChance("Dagger")!!, 1e-9)
        assertEquals(1.0 / 6, start.solutionChance("Kitchen")!!, 1e-9)
        assertNull(start.solutionChance("Rope")) // mine

        val k = Knowledge(game(Suggestion(ann, cards, bob), Suggestion(bob, listOf("Mayor Green", "Dagger", "Hall"), cat)))
        for ((_, category) in CardSet.CLASSIC.categories) {
            assertEquals(1.0, category.sumOf { k.solutionChance(it) ?: 0.0 }, 1e-9)
        }
        assertTrue(k.solutionChance("Rope")!! < k.solutionChance("Wrench")!!) // Bob may have shown the Rope
    }

    @Test fun cardCanBeRuledOutBeforeItsHolderIsKnown() {
        val two = Deals(
            listOf(listOf("a", "b", "c")), emptyList(),
            mapOf("a" to listOf(1, 2), "b" to listOf(1, 2, SOLUTION), "c" to listOf(1, 2, SOLUTION)), emptyList(),
        )
        assertEquals(0.0, two.share(SOLUTION, "a"), 0.0)
        assertNull(two.certain(1, "a"))
    }

    @Test fun solutionChancesIgnoreSuspects() {
        val evidence = Suggestion(ann, listOf("Miss Scarlett", "Dagger", "Kitchen"), bob)
        val wrong = Suggestion(ann, listOf("Mayor Green", "Rope", "Study"), null) // but the Study is mine
        val k = Knowledge(game(evidence, wrong))
        assertEquals(listOf(2), k.suspects)
        assertEquals(Knowledge(game(evidence)).solutionChance("Dagger")!!, k.solutionChance("Dagger")!!, 1e-9)
    }

    @Test fun marksAreExplained() {
        val k = Knowledge(
            game(
                Suggestion(ann, cards, cat), // Bob passed
                Suggestion(ME, listOf("Mayor Green", "Rope", "Library"), cat, "Library"), // Ann and Bob passed
                Suggestion(bob, listOf("Miss Scarlett", "Dagger", "Hall"), ann), // Cat and I passed
            ),
        )
        assertNull(k.contradiction)
        assertEquals(Explanation("You have Study", "It's in your hand.", hand = true), k.explain(ME, "Study"))
        assertEquals(Explanation("Bob doesn't have Rope", "Bob passed on #1.", listOf(1)), k.explain(bob, "Rope"))
        assertEquals(Explanation("Cat has Library", "Cat showed it to you in #2.", listOf(2)), k.explain(cat, "Library"))
        assertEquals("You have it.", k.explain(cat, "Study").reason)
        assertEquals("Library isn't the solution", k.explainSolution("Library").verdict)
        assertEquals("Cat has Library. Cat showed it to you in #2.", k.explainSolution("Library").reason)

        val maybe = k.explain(ann, "Dagger")
        assertEquals("Ann may have Dagger", maybe.verdict)
        assertEquals(listOf(3), maybe.entries)
        assertTrue(maybe.reason, maybe.reason.endsWith("It may be the card shown in #3."))
        assertTrue(k.explainSolution("Wrench").reason.contains("% of the deals"))
    }

    @Test fun deductionsAreExplained() {
        val narrowed = Knowledge(game(Suggestion(ann, cards, bob), hand = setOf("Library", "Rope")))
        assertEquals(
            Explanation("Bob has Chef White", "Bob disproved #1, but can't have Rope or Library.", listOf(1), hand = true),
            narrowed.explain(bob, "Chef White"),
        )
        val solved = Knowledge(game(Suggestion(ME, cards, null)))
        assertEquals(Explanation("Rope is the solution", "Nobody can have it.", listOf(1), hand = true), solved.explainSolution("Rope"))
        // Only counting shows this: Bob's one card is the one he showed me.
        val counted = Knowledge(game(Suggestion(ME, cards, bob, "Rope"), hand = setOf("Study")).copy(sizes = listOf(1, 8, 1, 8)))
        assertEquals("Bob doesn't have Kitchen", counted.explain(bob, "Kitchen").verdict)
        assertTrue(counted.explain(bob, "Kitchen").reason.startsWith("No other way"))
    }

    @Test fun nextSuggesterFollowsTheLastInTurnOrder() {
        assertEquals(ME, game().nextSuggester)
        assertEquals(cat, game(Suggestion(ME, cards, null), Suggestion(bob, cards, null)).nextSuggester)
        assertEquals(ME, game(Suggestion(cat, cards, null)).nextSuggester)
    }

    @Test fun exactHandSizesReplaceTheEvenDeal() {
        val hand = setOf("Rope", "Hall", "Study", "Library")
        val guess = Suggestion(ann, listOf("Chef White", "Dagger", "Kitchen"), bob)
        fun chance(bobs: Int) = Knowledge(game(guess, hand = hand).copy(sizes = listOf(4, 12 - bobs, bobs, 2))).chance(bob, "Dagger")!!
        assertTrue(chance(9) > chance(2))
        // Bob's only card is one he showed me, so he has nothing else.
        val k = Knowledge(game(Suggestion(ME, cards - "Library", bob, "Chef White"), hand = hand - "Rope").copy(sizes = listOf(3, 7, 1, 7)))
        assertEquals(false, k.holds(bob, "Kitchen"))
    }

    @Test fun suggestionsFollowTheirPlayersToNewSeats() {
        val old = game(Suggestion(ann, cards, cat), Suggestion(ME, cards, bob, "Rope"), Suggestion(cat, cards, null))
        // Cat moves ahead of Ann, Bob is renamed and Dan joins.
        val new = old.reseat(listOf("Me", "Cat", "Ann", "Rob", "Dan"), listOf(ME, cat, ann, bob, null), setOf("Hall"), 1, listOf(1, 5, 4, 4, 4))
        assertEquals(
            listOf(Suggestion(2, cards, 1), Suggestion(ME, cards, 3, "Rope"), Suggestion(1, cards, null)),
            new.suggestions,
        )
        assertEquals(setOf("Hall"), new.hand)
        assertEquals(1, new.firstDealt)
        assertEquals(listOf(1, 5, 4, 4, 4), new.sizes)
        assertTrue(old.mentions(cat))
        assertFalse(game(Suggestion(ann, cards, null)).mentions(bob))
    }

    /** Written before [Game.firstDealt] existed, with the class names since updated to this package. */
    @Test fun olderSavesStillLoad() {
        val bytes = java.util.Base64.getDecoder().decode(OLD_SAVE)
        val expected = Game(
            CardSet.WINERY, listOf("Me", "Ann", "Bob", "Cat"), setOf("Lady Rosé", "Corkscrew", "Terrace", "Lounge"),
            listOf(
                Suggestion(ME, listOf("Lord Malbec", "Wine Bottle", "Greenhouse"), bob, "Wine Bottle"),
                Suggestion(ann, listOf("Mayor Merlot", "Garden Stake", "Terrace"), null),
            ),
        )
        assertEquals(expected, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }

    private companion object {
        const val OLD_SAVE = "rO0ABXNyAClhcHAucGF0aW5hYW5kcG9saXNoLmdhbWVtYW5hZ2VyLmNsdWUuR2FtZQAAAAAAAAABAgAETAAHY2FyZFNldHQALkxhcHAvcGF0aW5h" +
            "YW5kcG9saXNoL2dhbWVtYW5hZ2VyL2NsdWUvQ2FyZFNldDtMAARoYW5kdAAPTGphdmEvdXRpbC9TZXQ7TAAHcGxheWVyc3QAEExqYXZhL3V0aWwvTG" +
            "lzdDtMAAtzdWdnZXN0aW9uc3EAfgADeHB+cgAsYXBwLnBhdGluYWFuZHBvbGlzaC5nYW1lbWFuYWdlci5jbHVlLkNhcmRTZXQAAAAAAAAAABIAAHhy" +
            "AA5qYXZhLmxhbmcuRW51bQAAAAAAAAAAEgAAeHB0AAZXSU5FUllzcgAXamF2YS51dGlsLkxpbmtlZEhhc2hTZXTYbNdald0qHgIAAHhyABFqYXZhLn" +
            "V0aWwuSGFzaFNldLpEhZWWuLc0AwAAeHB3DAAAAAg/QAAAAAAABHQACkxhZHkgUm9zw6l0AAlDb3Jrc2NyZXd0AAdUZXJyYWNldAAGTG91bmdleHNy" +
            "ABpqYXZhLnV0aWwuQXJyYXlzJEFycmF5TGlzdNmkPL7NiAbSAgABWwABYXQAE1tMamF2YS9sYW5nL09iamVjdDt4cHVyABNbTGphdmEubGFuZy5TdH" +
            "Jpbmc7rdJW5+kde0cCAAB4cAAAAAR0AAJNZXQAA0FubnQAA0JvYnQAA0NhdHNxAH4AEHVyADJbTGFwcC5wYXRpbmFhbmRwb2xpc2guZ2FtZW1hbmFn" +
            "ZXIuY2x1ZS5TdWdnZXN0aW9uO9jhY5nzuAoJAgAAeHAAAAACc3IAL2FwcC5wYXRpbmFhbmRwb2xpc2guZ2FtZW1hbmFnZXIuY2x1ZS5TdWdnZXN0aW" +
            "9uAAAAAAAAAAECAARJAAlzdWdnZXN0ZXJMAAVjYXJkc3EAfgADTAAJZGlzcHJvdmVydAATTGphdmEvbGFuZy9JbnRlZ2VyO0wABXNob3dudAASTGph" +
            "dmEvbGFuZy9TdHJpbmc7eHAAAAAAc3EAfgAQdXEAfgATAAAAA3QAC0xvcmQgTWFsYmVjdAALV2luZSBCb3R0bGV0AApHcmVlbmhvdXNlc3IAEWphdm" +
            "EubGFuZy5JbnRlZ2VyEuKgpPeBhzgCAAFJAAV2YWx1ZXhyABBqYXZhLmxhbmcuTnVtYmVyhqyVHQuU4IsCAAB4cAAAAAJxAH4AI3NxAH4AHAAAAAFz" +
            "cQB+ABB1cQB+ABMAAAADdAAMTWF5b3IgTWVybG90dAAMR2FyZGVuIFN0YWtlcQB+AA5wcA=="
    }
}
