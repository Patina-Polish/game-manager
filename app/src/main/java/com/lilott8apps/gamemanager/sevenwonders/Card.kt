package com.lilott8apps.gamemanager.sevenwonders

/** A color of cards, and the [line] their points go on, if they have any. Green cards score as science. */
enum class Kind(val title: String, val color: String, val line: Line? = null) {
    BROWN("Raw materials (brown)", "brown"),
    GRAY("Manufactured goods (gray)", "gray"),
    CIVILIAN("Civilian (blue)", "blue", Line.CIVILIAN),
    COMMERCIAL("Commercial (yellow)", "yellow", Line.COMMERCIAL),
    MILITARY("Military (red)", "red"),
    SCIENCE("Science (green)", "green"),
    GUILD("Guilds (purple)", "purple", Line.GUILDS),
}

/** Whose cards or wonder stages a card scores for. */
enum class Where { OWN, NEIGHBORS, ALL }

/**
 * A card of the second edition's base game. A copy joins the game at each player count in [added], such as 3 and 5. Gray
 * cards come in two ages, but nobody can build the same name twice, so they are listed once.
 *
 * [points] are its own or, if it counts something, for each [counts] card or wonder stage found [where] it looks.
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

    WORKERS_GUILD("Workers Guild", Kind.GUILD, 3, points = 1, counts = setOf(Kind.BROWN), where = Where.NEIGHBORS),
    CRAFTSMENS_GUILD("Craftsmens Guild", Kind.GUILD, 3, points = 2, counts = setOf(Kind.GRAY), where = Where.NEIGHBORS),
    MAGISTRATES_GUILD("Magistrates Guild", Kind.GUILD, 3, points = 1, counts = setOf(Kind.CIVILIAN), where = Where.NEIGHBORS),
    TRADERS_GUILD("Traders Guild", Kind.GUILD, 3, points = 1, counts = setOf(Kind.COMMERCIAL), where = Where.NEIGHBORS),
    SPIES_GUILD("Spies Guild", Kind.GUILD, 3, points = 1, counts = setOf(Kind.MILITARY), where = Where.NEIGHBORS),
    PHILOSOPHERS_GUILD("Philosophers Guild", Kind.GUILD, 3, points = 1, counts = setOf(Kind.SCIENCE), where = Where.NEIGHBORS),
    SHIPOWNERS_GUILD("Shipowners Guild", Kind.GUILD, 3, points = 1, counts = setOf(Kind.BROWN, Kind.GRAY, Kind.GUILD)),
    BUILDERS_GUILD("Builders Guild", Kind.GUILD, 3, points = 1, countsStages = true, where = Where.ALL),
    SCIENTISTS_GUILD("Scientists Guild", Kind.GUILD, 3, symbol = Symbol.ANY),
    /** Only with the whole wonder built. */
    DECORATORS_GUILD("Decorators Guild", Kind.GUILD, 3, points = 7);

    /** How many there are with this many players. The list has no counts for 8, so then there is one each. */
    fun copies(players: Int) = if (players > 7) players else added.count { it <= players }
}
