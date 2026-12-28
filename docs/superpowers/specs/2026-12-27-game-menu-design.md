# Menu for switching games

## Why

Only Back led to the list of games, one step at a time, so moving between games was slow.

## Behavior

- A menu button at the top left of every screen, including the opening list, setup, card picking and results, opens a drawer with all the games, the current one highlighted. The drawer doesn't open by swiping, because Android uses that edge for Back.
- Each game stays where it was left, including a half-entered suggestion, until Android closes the app.
- The app opens on the game used last. The full-page list appears only until a first game is chosen.
- Back closes the drawer, then steps back within a game, then leaves the app. This replaces "Back returns to the list" in the Game Manager design.

## Approaches

1. **Drawer (picked).** Has room for more games and leaves Clue's bottom bar alone.
2. **Bottom bar of games.** One tap, but it would clash with Clue's own bottom bar and fits about five games.
