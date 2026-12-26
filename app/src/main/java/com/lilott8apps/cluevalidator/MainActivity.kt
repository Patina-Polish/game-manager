package com.lilott8apps.cluevalidator

import android.os.Bundle
import android.util.AtomicFile
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lilott8apps.cluevalidator.ui.theme.ClueValidatorTheme
import java.io.File
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

class MainActivity : ComponentActivity() {
    private val file by lazy { AtomicFile(File(filesDir, "game")) }
    private var game by mutableStateOf<Game?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        game = load()
        enableEdgeToEdge()
        setContent {
            ClueValidatorTheme { TrackerApp(game, ::update) }
        }
    }

    private fun load(): Game? {
        if (!file.baseFile.exists()) return null
        return try {
            file.openRead().use { ObjectInputStream(it).readObject() as Game }
        } catch (e: Exception) {
            Log.e("Clue", "Could not read the saved game", e)
            Toast.makeText(this, "Could not read the saved game", Toast.LENGTH_LONG).show()
            null
        }
    }

    private fun update(new: Game?) {
        game = new
        if (new == null) return file.delete()
        try {
            val out = file.startWrite()
            try {
                ObjectOutputStream(out).apply { writeObject(new); flush() }
                file.finishWrite(out)
            } catch (e: IOException) {
                file.failWrite(out)
                throw e
            }
        } catch (e: IOException) {
            Log.e("Clue", "Could not save the game", e)
            Toast.makeText(this, "Could not save the game", Toast.LENGTH_LONG).show()
        }
    }
}
