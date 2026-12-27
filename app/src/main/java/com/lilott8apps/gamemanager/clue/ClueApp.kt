package com.lilott8apps.gamemanager.clue

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/** The Clue tracker, with the game it last saved. */
@Composable
fun ClueApp() {
    val context = LocalContext.current
    var game by remember { mutableStateOf(loadGame(context)) }
    TrackerApp(game) {
        game = it
        saveGame(context, it)
    }
}

private fun file(context: Context) = AtomicFile(File(context.filesDir, "clue"))

private fun loadGame(context: Context): Game? {
    val file = file(context)
    if (!file.baseFile.exists()) return null
    return try {
        file.openRead().use { ObjectInputStream(it).readObject() as Game }
    } catch (e: Exception) {
        Log.e("Clue", "Could not read the saved game", e)
        Toast.makeText(context, "Could not read the saved game", Toast.LENGTH_LONG).show()
        null
    }
}

/** Replaces the saved game, or erases it if [game] is null. */
internal fun saveGame(context: Context, game: Game?) {
    val file = file(context)
    if (game == null) return file.delete()
    try {
        val out = file.startWrite()
        try {
            ObjectOutputStream(out).apply { writeObject(game); flush() }
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    } catch (e: IOException) {
        Log.e("Clue", "Could not save the game", e)
        Toast.makeText(context, "Could not save the game", Toast.LENGTH_LONG).show()
    }
}
