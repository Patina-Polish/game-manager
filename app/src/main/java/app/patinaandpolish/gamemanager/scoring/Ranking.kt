package app.patinaandpolish.gamemanager.scoring

/** One player's points, line by line. [tiebreak] decides between equal totals. */
data class Score(val name: String, val parts: List<Pair<String, Int>>, val tiebreak: Int) {
    val total = parts.sumOf { it.second }
}

/** Players still tied after the tie-breaker share a [place]. */
data class Ranked(val place: Int, val score: Score)

fun ranked(scores: List<Score>): List<Ranked> {
    val order = compareByDescending(Score::total).thenByDescending(Score::tiebreak)
    return scores.sortedWith(order).map { score -> Ranked(1 + scores.count { order.compare(it, score) < 0 }, score) }
}

/** [tiebreaker]: what the tie-breaker counts, such as "coins". */
fun headline(ranked: List<Ranked>, tiebreaker: String): String {
    val winners = ranked.filter { it.place == 1 }.map { it.score }
    return when {
        winners.size > 1 -> winners.dropLast(1).joinToString { it.name } + " and ${winners.last().name} share the victory"
        ranked.count { it.score.total == winners.single().total } > 1 -> "${winners.single().name} wins the tie on $tiebreaker"
        else -> "${winners.single().name} wins"
    }
}

fun points(points: Int) = if (points == 1) "1 point" else "$points points"

/** What to call the player at [index], who may have no name yet. */
fun label(name: String, index: Int) = name.trim().ifEmpty { "Player ${index + 1}" }
