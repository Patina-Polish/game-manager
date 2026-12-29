package app.patinaandpolish.gamemanager.clue

import java.io.Serializable

const val MAX_PLAYERS = 6

/** A player being set up. [key] stays the same when they move. [old]: their index in the game being corrected, if any. */
data class Seat(val key: Int, val name: String, val old: Int?, val cards: Int) : Serializable

/**
 * A new game being set up, or corrections to an [old] one. Each choice returns a new setup.
 *
 * The first of [seats] is always me. With an uneven deal, [knowsFirst] works out everyone's number of cards from
 * [firstKey], who was dealt the first card, instead of what the seats say.
 */
data class Setup(
    val cardSet: CardSet,
    val seats: List<Seat>,
    val hand: Set<String>,
    val knowsFirst: Boolean,
    private val firstKey: Int?,
    /** Never used before, so a new player can't be mistaken for a removed one. */
    private val nextKey: Int,
    private val old: Game?,
) : Serializable {
    constructor() : this(CardSet.CLASSIC, List(3) { Seat(it, if (it == ME) "Me" else "", null, DEALT / 3) }, emptySet(), false, null, 3, null)

    constructor(old: Game) : this(
        old.cardSet,
        old.players.mapIndexed { i, name ->
            // Older saves have no counts, but my hand shows mine.
            Seat(i, name, i, old.sizes?.get(i) ?: old.hand.size.takeIf { i == ME } ?: (DEALT / old.players.size))
        },
        old.hand, old.firstDealt != null, old.firstDealt, old.players.size, old,
    )

    private val players get() = seats.map { it.name.trim() }

    /** What to call each player, even before they have a name. */
    val labels get() = players.mapIndexed { i, name -> name.ifEmpty { "Player ${i + 1}" } }

    /** Whether some players get more cards than others in an even deal. */
    val uneven get() = DEALT % seats.size != 0

    /** Whether the numbers of cards follow from who was dealt first. */
    val byFirst get() = uneven && knowsFirst

    /** Who was dealt first, if that matters and is chosen. */
    val first get() = seats.indexOfFirst { it.key == firstKey }.takeIf { byFirst && it >= 0 }

    private val sizes get() = seats.map { it.cards }.takeIf { !byFirst }

    /** How many cards each player may have: one number, unless it isn't known. */
    val possible: List<List<Int>>
        get() = handSizes(seats.size, first, sizes).let { all -> seats.indices.map { p -> all.map { it[p] }.distinct().sorted() } }

    /** What is still missing or wrong, or null if the game can start. */
    val problem: String?
        get() {
            val undealt = sizes?.let { DEALT - it.sum() } ?: 0
            val mine = possible[ME]
            return when {
                players.any { it.isEmpty() } || players.distinctBy { it.lowercase() }.size < players.size -> "Give every player a different name."
                byFirst && first == null -> "Choose who was dealt the first card."
                undealt > 0 -> "Give out $undealt more ${if (undealt == 1) "card" else "cards"} under Cards per player."
                undealt < 0 -> "Cards per player adds up to ${-undealt} too many."
                hand.isEmpty() -> "Select the cards in your hand."
                hand.size !in mine -> "You should have ${either(mine.map { "$it" })} cards."
                else -> null
            }
        }

    /** The finished game, or null while there is a [problem]. */
    fun game(): Game? = when {
        problem != null -> null
        old != null -> old.reseat(players, seats.map { it.old }, hand, first, sizes)
        else -> Game(cardSet, players, hand, firstDealt = first, sizes = sizes)
    }

    fun using(cardSet: CardSet) = if (cardSet == this.cardSet) this else copy(cardSet = cardSet, hand = emptySet())

    fun toggled(card: String) = copy(hand = if (card in hand) hand - card else hand + card)

    val canAdd get() = seats.size < MAX_PLAYERS

    fun added() = copy(nextKey = nextKey + 1).resized(seats + Seat(nextKey, "", null, 0))

    fun canRemove(seat: Seat) = seats.size > 2 && seat.key != seats[ME].key && !isInAGuess(seat)

    fun removed(seat: Seat) = resized(seats.filter { it.key != seat.key })

    /** Whether some player has to stay. */
    val anyInAGuess get() = seats.drop(1).any(::isInAGuess)

    private fun isInAGuess(seat: Seat) = seat.old != null && old?.mentions(seat.old) == true

    /** Another number of players shares the cards out differently. */
    private fun resized(new: List<Seat>) = copy(seats = new.map { it.copy(cards = DEALT / new.size) })

    /** Swaps with the player before (-1) or after (1), unless there is none. I stay first. */
    fun moved(key: Int, by: Int): Setup {
        val from = seats.indexOfFirst { it.key == key }
        val to = from + by
        if (from < 1 || to !in 1..seats.lastIndex) return this
        return copy(seats = seats.toMutableList().also { it.add(to, it.removeAt(from)) })
    }

    fun named(key: Int, name: String) = changed(key) { it.copy(name = name) }

    fun counted(key: Int, cards: Int) = changed(key) { it.copy(cards = cards) }

    private fun changed(key: Int, change: (Seat) -> Seat) = copy(seats = seats.map { if (it.key == key) change(it) else it })

    fun knowingFirst(knows: Boolean) = copy(knowsFirst = knows)

    fun dealtFirst(player: Int) = copy(firstKey = seats[player].key)

    private companion object { const val serialVersionUID = 1L }
}
