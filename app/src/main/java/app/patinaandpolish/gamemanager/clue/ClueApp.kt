package app.patinaandpolish.gamemanager.clue

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.patinaandpolish.gamemanager.rememberSaved
import app.patinaandpolish.gamemanager.save

private const val FILE = "clue"

/** The Clue tracker, with the game it last saved. */
@Composable
fun ClueApp() {
    var game by rememberSaved<Game>(FILE)
    TrackerApp(game) { game = it }
}

/** Replaces the saved game, or erases it if [game] is null. */
internal fun saveGame(context: Context, game: Game?) = save(context, FILE, game)
