package app.patinaandpolish.gamemanager.sevenwonders

/**
 * What building a stage scores. [symbol]: also a science symbol of its owner's choice. [halves]: what to call its two halves,
 * if only one can be built. Only the first half scores. [buries]: a leader, for double their cost.
 */
class Stage(val points: Int = 0, val symbol: Boolean = false, val halves: Pair<String, String>? = null, val buries: Boolean = false)

/** A wonder of the second edition, and its sides. */
enum class Wonder(
    val title: String,
    private val day: List<Stage>,
    private val night: List<Stage>,
    val expansion: Expansion? = null,
    /** Whether its stages can be built in any order. */
    val anyOrder: Boolean = false,
) {
    ALEXANDRIA("Alexandria", points(3, 0, 7), points(0, 0, 7)),
    BABYLON("Babylon", listOf(Stage(3), Stage(symbol = true), Stage(7)), listOf(Stage(), Stage(symbol = true))),
    EPHESOS("Éphesos", points(3, 0, 7), points(2, 3, 5)),
    GIZAH("Gizah", points(3, 5, 7), points(3, 5, 5, 7)),
    HALIKARNASSOS("Halikarnassos", points(3, 0, 7), points(2, 1, 0)),
    OLYMPIA("Olympía", points(3, 0, 7), points(2, 3, 5)),
    RHODOS("Rhódos", points(3, 0, 7), points(3, 4)),
    BYZANTIUM("Byzantium", points(3, 4, 7), points(4, 6), Expansion.CITIES),
    PETRA("Petra", points(3, 7, 7), points(3, 14), Expansion.CITIES),
    ABU_SIMBEL("Abu Simbel", listOf(Stage(3), Stage(5), Stage(buries = true)), List(2) { Stage(buries = true) }, Expansion.LEADERS),
    ROMA("Roma", points(4, 6), points(0, 3, 3), Expansion.LEADERS),
    SIRACUSA("Siracusa", points(0, 3, 0), points(0, 0, 0), Expansion.ARMADA, anyOrder = true),
    CARTHAGE(
        "Carthage", points(3, 2, 7),
        listOf(Stage(4, halves = "Coins and 4 points" to "Military"), Stage(symbol = true, halves = "Science symbol" to "Discarded card")),
        Expansion.EDIFICE,
    ),
    UR("Ur", points(3, 0, 7), points(0, 0, 0), Expansion.EDIFICE);

    fun stages(night: Boolean) = if (night) this.night else day
}

private fun points(vararg points: Int) = points.map { Stage(it) }

/** A military token. */
enum class Token(val title: String, val points: Int) {
    ONE("1 point", 1), THREE("3 points", 3), FIVE("5 points", 5), DEFEAT("Defeats", -1)
}
