package app.patinaandpolish.gamemanager.sevenwonders

/**
 * A color of cards, or leaders or islands, and the [line] their points go on, if they have any. Green cards score as science.
 * [unique]: there is one of each.
 */
enum class Kind(val title: String, val color: String, val line: Line? = null, val unique: Boolean = false, val expansion: Expansion? = null) {
    BROWN("Raw materials (brown)", "brown"),
    GRAY("Manufactured goods (gray)", "gray"),
    CIVILIAN("Civilian (blue)", "blue", Line.CIVILIAN),
    COMMERCIAL("Commercial (yellow)", "yellow", Line.COMMERCIAL),
    MILITARY("Military (red)", "red"),
    SCIENCE("Science (green)", "green"),
    GUILD("Guilds (purple)", "purple", Line.GUILDS, unique = true),
    BLACK("Black cards", "black", Line.BLACK, unique = true, Expansion.CITIES),
    LEADER("Leaders", "leader", Line.LEADERS, unique = true, Expansion.LEADERS),
    ISLAND("Islands", "island", Line.ISLANDS, unique = true, Expansion.ARMADA);

    /** Whether they are played in the three ages. */
    val ofAges get() = this != LEADER && this != ISLAND

    /** What to call several. */
    val plural get() = if (ofAges) "$color cards" else "${color}s"
}

/** Whose cards or wonder stages a card scores for. */
enum class Where { OWN, NEIGHBORS, ALL }

/** A way to score that is more than counting cards or stages: the points for a player with these neighbors, and [note] to explain it. */
class Rule(val note: String, val points: (Player, List<Player>) -> Int)

private fun own(note: String, points: (Player) -> Int) = Rule(note) { player, _ -> points(player) }

private fun most(what: String, count: (Player) -> Int) = Rule("5 if you have more $what than each neighbor") { player, neighbors ->
    if (neighbors.all { count(player) > count(it) }) 5 else 0
}

private fun most(kind: Kind) = most(kind.plural) { it.count(kind) }

/** How it changes the symbols, which score as science. */
private fun science(note: String) = own("$note, under science") { 0 }

private const val MOST = "adding a symbol you have the most of"
private const val COPIES = "copying a symbol of your neighbors' green cards"

/**
 * A card of the second edition. A copy joins the game at each player count in [added], such as 3 and 5. If it is [unique],
 * there is one, from that many players on. Gray cards come in two ages, but nobody can build the same name twice, so they are listed once.
 * Black cards, leaders and islands that don't score are left out: a player enters how many [others][Player.others] they have.
 *
 * [points] are its own or, if it counts something, for each [counts] card or wonder stage found [where] it looks. A [rule]
 * replaces them.
 */
enum class Card(
    val title: String,
    val kind: Kind,
    private vararg val added: Int,
    val points: Int = 0,
    val symbol: Symbol? = null,
    val counts: Set<Kind> = emptySet(),
    val countsStages: Boolean = false,
    val where: Where = Where.OWN,
    val rule: Rule? = null,
    /** Another expansion it needs besides its kind's. */
    with: Expansion? = null,
    /** Sold on its own. */
    val promo: Boolean = false,
) {
    LUMBER_YARD("Lumber Yard", Kind.BROWN, 3, 4),
    ORE_VEIN("Ore Vein", Kind.BROWN, 3, 4),
    STONE_PIT("Stone Pit", Kind.BROWN, 3, 5),
    CLAY_POOL("Clay Pool", Kind.BROWN, 3, 5),
    TIMBER_YARD("Timber Yard", Kind.BROWN, 3),
    CLAY_PIT("Clay Pit", Kind.BROWN, 3),
    EXCAVATION("Excavation", Kind.BROWN, 4),
    FOREST_CAVE("Forest Cave", Kind.BROWN, 5),
    TREE_FARM("Tree Farm", Kind.BROWN, 6),
    MINE("Mine", Kind.BROWN, 6),
    SAWMILL("Sawmill", Kind.BROWN, 3, 4),
    FOUNDRY("Foundry", Kind.BROWN, 3, 4),
    QUARRY("Quarry", Kind.BROWN, 3, 4),
    BRICKYARD("Brickyard", Kind.BROWN, 3, 4),

    GLASSWORKS("Glassworks", Kind.GRAY, 3, 3, 5, 6),
    PRESS("Press", Kind.GRAY, 3, 3, 5, 6),
    LOOM("Loom", Kind.GRAY, 3, 3, 5, 6),

    ALTAR("Altar", Kind.CIVILIAN, 3, 5, points = 3),
    THEATER("Theater", Kind.CIVILIAN, 3, 6, points = 3),
    WELL("Well", Kind.CIVILIAN, 4, 7, points = 3),
    BATHS("Baths", Kind.CIVILIAN, 3, 7, points = 3),
    COURTHOUSE("Courthouse", Kind.CIVILIAN, 3, 5, points = 4),
    TEMPLE("Temple", Kind.CIVILIAN, 3, 6, points = 4),
    STATUE("Statue", Kind.CIVILIAN, 3, 7, points = 4),
    AQUEDUCT("Aqueduct", Kind.CIVILIAN, 3, 7, points = 5),
    GARDENS("Gardens", Kind.CIVILIAN, 3, 4, points = 5),
    SENATE("Senate", Kind.CIVILIAN, 3, 5, points = 6),
    TOWN_HALL("Town Hall", Kind.CIVILIAN, 3, 6, points = 6),
    PANTHEON("Pantheon", Kind.CIVILIAN, 3, 6, points = 7),
    PALACE("Palace", Kind.CIVILIAN, 3, 7, points = 8),

    TAVERN("Tavern", Kind.COMMERCIAL, 4, 5, 7),
    WEST_TRADING_POST("West Trading Post", Kind.COMMERCIAL, 3, 7),
    EAST_TRADING_POST("East Trading Post", Kind.COMMERCIAL, 3, 7),
    MARKETPLACE("Marketplace", Kind.COMMERCIAL, 3, 6),
    CARAVANSERY("Caravansery", Kind.COMMERCIAL, 3, 5, 6),
    FORUM("Forum", Kind.COMMERCIAL, 3, 6, 7),
    VINEYARD("Vineyard", Kind.COMMERCIAL, 3, 6),
    BAZAAR("Bazaar", Kind.COMMERCIAL, 4, 7),
    LIGHTHOUSE("Lighthouse", Kind.COMMERCIAL, 3, 6, points = 1, counts = setOf(Kind.COMMERCIAL)),
    HAVEN("Haven", Kind.COMMERCIAL, 3, 4, points = 1, counts = setOf(Kind.BROWN)),
    CHAMBER_OF_COMMERCE("Chamber of Commerce", Kind.COMMERCIAL, 4, 6, points = 2, counts = setOf(Kind.GRAY)),
    LUDUS("Ludus", Kind.COMMERCIAL, 5, 7, points = 1, counts = setOf(Kind.MILITARY)),
    ARENA("Arena", Kind.COMMERCIAL, 3, 5, points = 1, countsStages = true),

    GUARD_TOWER("Guard Tower", Kind.MILITARY, 3, 4),
    BARRACKS("Barracks", Kind.MILITARY, 3, 5),
    STOCKADE("Stockade", Kind.MILITARY, 3, 7),
    STABLES("Stables", Kind.MILITARY, 3, 5),
    ARCHERY_RANGE("Archery Range", Kind.MILITARY, 3, 6),
    WALLS("Walls", Kind.MILITARY, 3, 7),
    TRAINING_GROUND("Training Ground", Kind.MILITARY, 4, 6, 7),
    ARSENAL("Arsenal", Kind.MILITARY, 3, 5),
    SIEGE_WORKSHOP("Siege Workshop", Kind.MILITARY, 3, 5),
    FORTIFICATIONS("Fortifications", Kind.MILITARY, 3, 7),
    CIRCUS("Circus", Kind.MILITARY, 4, 6),
    CASTRUM("Castrum", Kind.MILITARY, 4, 7),

    SCRIPTORIUM("Scriptorium", Kind.SCIENCE, 3, 4, symbol = Symbol.TABLET),
    APOTHECARY("Apothecary", Kind.SCIENCE, 3, 5, symbol = Symbol.COMPASS),
    WORKSHOP("Workshop", Kind.SCIENCE, 3, 7, symbol = Symbol.GEAR),
    DISPENSARY("Dispensary", Kind.SCIENCE, 3, 4, symbol = Symbol.COMPASS),
    LABORATORY("Laboratory", Kind.SCIENCE, 3, 5, symbol = Symbol.GEAR),
    LIBRARY("Library", Kind.SCIENCE, 3, 6, symbol = Symbol.TABLET),
    SCHOOL("School", Kind.SCIENCE, 3, 7, symbol = Symbol.TABLET),
    UNIVERSITY("University", Kind.SCIENCE, 3, 4, symbol = Symbol.TABLET),
    STUDY("Study", Kind.SCIENCE, 3, 5, symbol = Symbol.GEAR),
    LODGE("Lodge", Kind.SCIENCE, 3, 6, symbol = Symbol.COMPASS),
    ACADEMY("Academy", Kind.SCIENCE, 3, 7, symbol = Symbol.COMPASS),
    OBSERVATORY("Observatory", Kind.SCIENCE, 3, 7, symbol = Symbol.GEAR),

    WORKERS_GUILD("Workers Guild", Kind.GUILD, points = 1, counts = setOf(Kind.BROWN), where = Where.NEIGHBORS),
    CRAFTSMENS_GUILD("Craftsmens Guild", Kind.GUILD, points = 2, counts = setOf(Kind.GRAY), where = Where.NEIGHBORS),
    MAGISTRATES_GUILD("Magistrates Guild", Kind.GUILD, points = 1, counts = setOf(Kind.CIVILIAN), where = Where.NEIGHBORS),
    TRADERS_GUILD("Traders Guild", Kind.GUILD, points = 1, counts = setOf(Kind.COMMERCIAL), where = Where.NEIGHBORS),
    SPIES_GUILD("Spies Guild", Kind.GUILD, points = 1, counts = setOf(Kind.MILITARY), where = Where.NEIGHBORS),
    PHILOSOPHERS_GUILD("Philosophers Guild", Kind.GUILD, points = 1, counts = setOf(Kind.SCIENCE), where = Where.NEIGHBORS),
    SHIPOWNERS_GUILD("Shipowners Guild", Kind.GUILD, points = 1, counts = setOf(Kind.BROWN, Kind.GRAY, Kind.GUILD)),
    BUILDERS_GUILD("Builders Guild", Kind.GUILD, points = 1, countsStages = true, where = Where.ALL),
    SCIENTISTS_GUILD("Scientists Guild", Kind.GUILD, symbol = Symbol.ANY),
    DECORATORS_GUILD("Decorators Guild", Kind.GUILD, rule = own("7 if the whole wonder is built") { if (it.wholeWonder) 7 else 0 }),
    DIPLOMATS_GUILD(
        "Diplomats Guild", Kind.GUILD, points = 1, counts = setOf(Kind.LEADER), where = Where.NEIGHBORS, with = Expansion.LEADERS,
    ),
    SHADOW_GUILD("Shadow Guild", Kind.GUILD, points = 1, counts = setOf(Kind.BLACK), where = Where.NEIGHBORS, with = Expansion.CITIES),
    ARCHITECTS_GUILD("Architects Guild", Kind.GUILD, points = 3, counts = setOf(Kind.GUILD), where = Where.NEIGHBORS, promo = true),
    FORGERS_GUILD("Forgers Guild", Kind.GUILD, points = 5, promo = true),
    GAMERS_GUILD(
        "Gamers Guild", Kind.GUILD, promo = true,
        rule = Rule("1 for every 3 coins your neighbors have together, 10 at most") { _, neighbors -> minOf(10, neighbors.sumOf { it.coins } / 3) },
    ),

    CITY_GATES("City Gates", Kind.BLACK, points = 4),
    CUSTOMS("Customs", Kind.BLACK, points = 4),
    HIDEOUT("Hideout", Kind.BLACK, points = 2),
    CELLS("Cells", Kind.BLACK, rule = own("2 for each 1 point token") { 2 * it.count(Token.ONE) }),
    RESIDENCE("Residence", Kind.BLACK, points = 1),
    PIGEONHOLE("Pigeonhole", Kind.BLACK, rule = science(COPIES)),
    /** The wiki says 2 points on one page and 1 on another. Not checked with the printed card. */
    ARCHITECT_FIRM("Architect Firm", Kind.BLACK, points = 2),
    TABULARIUM("Tabularium", Kind.BLACK, points = 6),
    TRADE_CENTER("Trade Center", Kind.BLACK, points = 6),
    LAIR("Lair", Kind.BLACK, points = 3),
    SEPULCHER("Sepulcher", Kind.BLACK, points = 4),
    GUARDHOUSE("Guardhouse", Kind.BLACK, rule = own("3 for each 3 point token") { 3 * it.count(Token.THREE) }),
    CONSULATE("Consulate", Kind.BLACK, points = 2),
    BAND_OF_SPIES("Band of Spies", Kind.BLACK, rule = science(COPIES)),
    CAPITOL("Capitol", Kind.BLACK, points = 8),
    MINT("Mint", Kind.BLACK, points = 8),
    BROTHERHOOD("Brotherhood", Kind.BLACK, points = 4),
    CHAMBER_OF_BUILDERS("Chamber of Builders", Kind.BLACK, points = 4),
    CENOTAPH("Cenotaph", Kind.BLACK, points = 5),
    SECRET_NETWORK("Secret Network", Kind.BLACK, points = 1, counts = setOf(Kind.BLACK)),
    SLAVE_MARKET("Slave Market", Kind.BLACK, rule = own("1 for each victory token") { it.victories }),
    PRISON("Prison", Kind.BLACK, rule = own("4 for each 5 point token") { 4 * it.count(Token.FIVE) }),
    EMBASSY("Embassy", Kind.BLACK, points = 2),
    TORTURE_CHAMBER("Torture Chamber", Kind.BLACK, rule = science(COPIES)),

    EUCLID("Euclid", Kind.LEADER, symbol = Symbol.COMPASS),
    PTOLEMY("Ptolemy", Kind.LEADER, symbol = Symbol.TABLET),
    PYTHAGORAS("Pythagoras", Kind.LEADER, symbol = Symbol.GEAR),
    SAPPHO("Sappho", Kind.LEADER, points = 2),
    ZENOBIA("Zenobia", Kind.LEADER, points = 3),
    NEFERTITI("Nefertiti", Kind.LEADER, points = 4),
    CLEOPATRA("Cleopatra", Kind.LEADER, points = 5),
    PHIDIAS("Phidias", Kind.LEADER, points = 1, counts = setOf(Kind.BROWN)),
    PRAXITELES("Praxiteles", Kind.LEADER, points = 2, counts = setOf(Kind.GRAY)),
    NEBUCHADNEZZAR("Nebuchadnezzar", Kind.LEADER, points = 1, counts = setOf(Kind.CIVILIAN)),
    VARRO("Varro", Kind.LEADER, points = 1, counts = setOf(Kind.COMMERCIAL)),
    PERICLES("Pericles", Kind.LEADER, points = 2, counts = setOf(Kind.MILITARY)),
    HYPATIA("Hypatia", Kind.LEADER, points = 1, counts = setOf(Kind.SCIENCE)),
    HIRAM("Hiram", Kind.LEADER, points = 2, counts = setOf(Kind.GUILD)),
    MIDAS("Midas", Kind.LEADER, rule = own("1 for every 3 coins") { it.coins / 3 }),
    AMYTIS("Amytis", Kind.LEADER, points = 2, countsStages = true),
    ALEXANDER("Alexander", Kind.LEADER, rule = own("1 for each victory token") { it.victories }),
    JUSTINIAN("Justinian", Kind.LEADER, rule = own("3 for each set of blue, red and green cards") { 3 * it.sets(Kind.CIVILIAN, Kind.MILITARY, Kind.SCIENCE) }),
    PLATO(
        "Plato", Kind.LEADER,
        rule = own("7 for each set of brown, gray, blue, yellow, red, green and purple cards") {
            7 * it.sets(Kind.BROWN, Kind.GRAY, Kind.CIVILIAN, Kind.COMMERCIAL, Kind.MILITARY, Kind.SCIENCE, Kind.GUILD)
        },
    ),
    ARISTOTLE("Aristotle", Kind.LEADER, rule = science("making each set of symbols worth 10")),
    AGANICE("Aganice", Kind.LEADER, rule = science("swapping one symbol")),
    ENHEDUANIA("Enheduania", Kind.LEADER, rule = science(MOST)),
    PHRYNE("Phryne", Kind.LEADER, rule = most(Kind.CIVILIAN)),
    CORNELIA("Cornelia", Kind.LEADER, rule = most(Kind.COMMERCIAL)),
    EURYPTYLE("Euryptyle", Kind.LEADER, rule = most(Kind.MILITARY)),
    THEANO("Theano", Kind.LEADER, rule = most(Kind.SCIENCE)),
    MAKEDA("Makeda", Kind.LEADER, rule = most("coins") { it.coins }),
    CYNISCA("Cynisca", Kind.LEADER, rule = own("6 if you have no defeat tokens") { if (it.count(Token.DEFEAT) == 0) 6 else 0 }),
    GORGO(
        "Gorgo", Kind.LEADER,
        rule = own("each pair of the same victory token, at that token's value") { player ->
            (Token.entries - Token.DEFEAT).sumOf { player.count(it) / 2 * it.points }
        },
    ),
    AGRIPPINA("Agrippina", Kind.LEADER, rule = own("7 if you have no other leader") { if (it.count(Kind.LEADER) == 1) 7 else 0 }),
    ASPASIA("Aspasia", Kind.LEADER, points = 2, with = Expansion.CITIES),
    DARIUS("Darius", Kind.LEADER, points = 1, counts = setOf(Kind.BLACK), with = Expansion.CITIES),

    DRY_HOLD("Dry Hold", Kind.CIVILIAN, with = Expansion.ARMADA),
    CONSTRUCTION_ZONE("Construction Zone", Kind.CIVILIAN, with = Expansion.ARMADA),
    SHIP_REPAIR("Ship Repair", Kind.CIVILIAN, points = 2, with = Expansion.ARMADA),
    BOATHOUSE("Boathouse", Kind.CIVILIAN, points = 3, with = Expansion.ARMADA),
    HARBOR_MASTERS_OFFICE("Harbor Master's Office", Kind.CIVILIAN, points = 4, with = Expansion.ARMADA),
    NAVAL_HEADQUARTERS("Naval Headquarters", Kind.CIVILIAN, points = 5, with = Expansion.ARMADA),
    PIRATE_HIDEOUT("Pirate Hideout", Kind.COMMERCIAL, with = Expansion.ARMADA),
    EASTERN_EMPORIUM("Eastern Emporium", Kind.COMMERCIAL, 4, with = Expansion.ARMADA),
    PIRATES_DEN("Pirate's Den", Kind.COMMERCIAL, with = Expansion.ARMADA),
    WESTERN_EMPORIUM("Western Emporium", Kind.COMMERCIAL, 4, with = Expansion.ARMADA),
    PIRATE_CREW("Pirate Crew", Kind.COMMERCIAL, points = 4, with = Expansion.ARMADA),
    PORT_CUSTOMS("Port Customs", Kind.COMMERCIAL, rule = own("double your commercial level") { 2 * it.commercialLevel }, with = Expansion.ARMADA),
    COASTAL_DEFENSES("Coastal Defenses", Kind.MILITARY, with = Expansion.ARMADA),
    PONTOON("Pontoon", Kind.MILITARY, 4, with = Expansion.ARMADA),
    FORTIFIED_PORT("Fortified Port", Kind.MILITARY, with = Expansion.ARMADA),
    BALLISTA("Ballista", Kind.MILITARY, 4, with = Expansion.ARMADA),
    COASTAL_FORTIFICATIONS("Coastal Fortifications", Kind.MILITARY, with = Expansion.ARMADA),
    PIER("Pier", Kind.MILITARY, 4, with = Expansion.ARMADA),
    HELMSMANS_REST("Helmsman's Rest", Kind.SCIENCE, with = Expansion.ARMADA),
    CABINET_OF_EXPLORERS("Cabinet of Explorers", Kind.SCIENCE, rule = science(MOST), with = Expansion.ARMADA),
    CARTOGRAPHERS_OFFICE("Cartographer's Office", Kind.SCIENCE, with = Expansion.ARMADA),
    NAVIGATION_FIRM("Navigation Firm", Kind.SCIENCE, rule = science(MOST), with = Expansion.ARMADA),
    NAUTICAL_ARCHIVES("Nautical Archives", Kind.SCIENCE, with = Expansion.ARMADA),
    CIRCLE_OF_CAPTAINS("Circle of Captains", Kind.SCIENCE, rule = science(MOST), with = Expansion.ARMADA),

    /** Islands, from level 1 to 3. */
    INHABITED_ISLAND("Inhabited Island", Kind.ISLAND, points = 3),
    OASIS_OF_STATUES("Oasis of Statues", Kind.ISLAND, points = 5),
    PIRATE_OASIS("Pirate Oasis", Kind.ISLAND, points = 3),
    GOLDEN_ARCHIPELAGO("Golden Archipelago", Kind.ISLAND, symbol = Symbol.ANY),
    EMERALD_ARCHIPELAGO("Emerald Archipelago", Kind.ISLAND, rule = science(MOST)),
    ROYAL_ARCHIPELAGO("Royal Archipelago", Kind.ISLAND, points = 7),
    LUSH_ARCHIPELAGO("Lush Archipelago", Kind.ISLAND, rule = own("double your commercial level") { 2 * it.commercialLevel }),
    RAINBOW_ARCHIPELAGO(
        "Rainbow Archipelago", Kind.ISLAND,
        rule = own("1 for each card of the color you have the most of") { player -> Kind.entries.filter { it.ofAges }.maxOf(player::count) },
    ),
    SHELTERED_ARCHIPELAGO("Sheltered Archipelago", Kind.ISLAND, points = 2, counts = setOf(Kind.ISLAND)),

    ENGINEERS_GUILD(
        "Engineers Guild", Kind.GUILD, with = Expansion.EDIFICE,
        rule = own("7 if you have a pawn from each age") { player -> if (AGES.all { (player.pawns[it] ?: 0) > 0 }) 7 else 0 },
    );

    val unique = kind.unique || with == Expansion.ARMADA

    /** The expansions it is played with. */
    val needs = setOfNotNull(kind.expansion, with)

    /** How many there are with this many players. The list has no counts for 8, so then there is one each. */
    fun copies(players: Int) = when {
        unique -> if (added.all { it <= players }) 1 else 0
        players > 7 -> players
        else -> added.count { it <= players }
    }
}
