package app.patinaandpolish.gamemanager

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

/** What was last saved in [file], or null. Setting it saves it, and setting null erases it. */
@Composable
internal inline fun <reified T : Serializable> rememberSaved(file: String): MutableState<T?> {
    val context = LocalContext.current
    return remember { Saved(mutableStateOf(load(context, file) { it as T })) { save(context, file, it) } }
}

@PublishedApi
internal class Saved<T>(private val state: MutableState<T>, private val save: (T) -> Unit) : MutableState<T> by state {
    override var value: T
        get() = state.value
        set(new) {
            state.value = new
            save(new)
        }

    override fun component2(): (T) -> Unit = { value = it }
}

private fun file(context: Context, name: String) = AtomicFile(File(context.filesDir, name))

internal fun <T> load(context: Context, name: String, cast: (Any) -> T): T? {
    val file = file(context, name)
    if (!file.baseFile.exists()) return null
    return try {
        cast(file.openRead().use { ObjectInputStream(it).readObject() })
    } catch (e: Exception) {
        Log.e("GameManager", "Could not read the saved game in $name", e)
        Toast.makeText(context, "Could not read the saved game", Toast.LENGTH_LONG).show()
        null
    }
}

/** Replaces what is saved, or erases it if [game] is null. */
internal fun save(context: Context, name: String, game: Serializable?) {
    val file = file(context, name)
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
        Log.e("GameManager", "Could not save the game in $name", e)
        Toast.makeText(context, "Could not save the game", Toast.LENGTH_LONG).show()
    }
}
