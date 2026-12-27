package com.lilott8apps.gamemanager

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.lilott8apps.gamemanager.clue.ClueApp
import com.lilott8apps.gamemanager.sevenwonders.SevenWondersApp
import com.lilott8apps.gamemanager.sevenwondersduel.DuelApp

/** The games on the list, in order. Each keeps its code in its own package. */
private enum class GameApp(val title: String, val icon: Int, val content: @Composable () -> Unit) {
    CLUE("Clue", R.drawable.ic_game_clue, { ClueApp() }),
    DUEL("7 Wonders Duel", R.drawable.ic_game_duel, { DuelApp() }),
    SEVEN_WONDERS("7 Wonders", R.drawable.ic_game_wonders, { SevenWondersApp() }),
}

@Composable
fun GameManagerApp() {
    var open by rememberSaveable { mutableStateOf<GameApp?>(null) }
    val app = open
    if (app == null) {
        GameList { open = it }
    } else {
        // Comes before the game, so that the game's own Back steps win.
        BackHandler { open = null }
        app.content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameList(onOpen: (GameApp) -> Unit) {
    Scaffold(topBar = { TopAppBar({ Text(stringResource(R.string.app_name)) }) }) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            items(GameApp.entries) {
                ListItem(
                    headlineContent = { Text(it.title) },
                    modifier = Modifier.clickable { onOpen(it) },
                    leadingContent = { Image(painterResource(it.icon), null) },
                )
            }
        }
    }
}
