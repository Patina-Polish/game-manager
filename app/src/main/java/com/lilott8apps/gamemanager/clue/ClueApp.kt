package com.lilott8apps.gamemanager.clue

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.lilott8apps.gamemanager.rememberSaved
import com.lilott8apps.gamemanager.save

private const val FILE = "clue"

/** The Clue tracker, with the game it last saved. */
@Composable
fun ClueApp() {
    var game by rememberSaved<Game>(FILE)
    TrackerApp(game) { game = it }
}

/** Replaces the saved game, or erases it if [game] is null. */
internal fun saveGame(context: Context, game: Game?) = save(context, FILE, game)
