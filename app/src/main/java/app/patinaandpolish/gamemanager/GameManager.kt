package app.patinaandpolish.gamemanager

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.patinaandpolish.gamemanager.clue.ClueApp
import app.patinaandpolish.gamemanager.sevenwonders.SevenWondersApp
import app.patinaandpolish.gamemanager.sevenwondersduel.DuelApp
import app.patinaandpolish.gamemanager.ui.LocalOpenMenu
import app.patinaandpolish.gamemanager.ui.MenuButton
import kotlinx.coroutines.launch

/** The games on the list, in order. Each keeps its code in its own package. */
private enum class GameApp(val title: String, val icon: Int, val content: @Composable () -> Unit) {
    CLUE("Clue", R.drawable.ic_game_clue, { ClueApp() }),
    DUEL("7 Wonders Duel", R.drawable.ic_game_duel, { DuelApp() }),
    SEVEN_WONDERS("7 Wonders", R.drawable.ic_game_wonders, { SevenWondersApp() }),
}

@Composable
fun GameManagerApp() {
    var open by rememberSaved<GameApp>("open")
    val app = open
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    // Keeps each game's place while another is open.
    val places = rememberSaveableStateHolder()
    ModalNavigationDrawer(
        drawerContent = {
            Menu(app) {
                open = it
                scope.launch { drawer.close() }
            }
        },
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen, // the edge is Android's, for Back
    ) {
        val openMenu = {
            focus.clearFocus() // hides the keyboard
            scope.launch { drawer.open() }
            Unit
        }
        CompositionLocalProvider(LocalOpenMenu provides openMenu) {
            if (app == null) GameList { open = it } else places.SaveableStateProvider(app) { app.content() }
        }
    }
    // Added only once open, so that it comes before the game's own Back steps.
    if (drawer.isOpen) BackHandler { scope.launch { drawer.close() } }
}

@Composable
private fun Menu(current: GameApp?, onOpen: (GameApp) -> Unit) {
    ModalDrawerSheet {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.app_name), Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            GameApp.entries.forEach {
                NavigationDrawerItem(
                    label = { Text(it.title) },
                    selected = it == current,
                    onClick = { onOpen(it) },
                    icon = { Image(painterResource(it.icon), null, Modifier.size(40.dp)) },
                )
            }
        }
    }
}

/** Shown until a first game is chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameList(onOpen: (GameApp) -> Unit) {
    Scaffold(topBar = { TopAppBar({ Text(stringResource(R.string.app_name)) }, navigationIcon = { MenuButton() }) }) { padding ->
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
