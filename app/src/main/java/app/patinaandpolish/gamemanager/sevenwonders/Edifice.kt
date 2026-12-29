package app.patinaandpolish.gamemanager.sevenwonders

/** The three ages, from 0. */
val AGES = 0..2

/** Something players build together in one [age]. [reward]: for each pawn, once it is finished, if that scores. */
enum class Edifice(val title: String, val age: Int, val note: String? = null, val reward: (Player) -> Int = { 0 }) {
    MONEY_CHANGER("Money Changer", 0),
    CURTAIN_WALL("Curtain Wall", 0),
    OUTPOST("Outpost", 0),
    BELVEDERE("Belvedere", 0, "1 for each wonder stage", { it.stagesBuilt }),
    ARTISAN_DISTRICT("Artisan District", 0, "3 for each set of a brown and a gray card", { 3 * it.sets(Kind.BROWN, Kind.GRAY) }),

    AUCTION_HOUSE("Auction House", 1),
    RIVER_PORT("River Port", 1),
    FACTORY("Factory", 1),
    STAGING_CAMP("Staging Camp", 1),
    AMPHITHEATER("Amphitheater", 1, "1 for each blue card", { it.count(Kind.CIVILIAN) }),

    GOLD_RESERVES("Gold Reserves", 2),
    CONCENTRIC_CASTLE("Concentric Castle", 2),
    MILITARY_SCHOOL("Military School", 2),
    ARCHIVES("Archives", 2, "1 for each color of card", { player -> Kind.entries.count { it.ofAges && player.count(it) > 0 } }),
    /** [Game.agora] works out its reward. */
    AGORA("Agora", 2, "your best guild a second time"),
}
