# Game Manager restructure

## Why

One app for game night: pick a game, get its tool. Clue is the first. 7 Wonders Duel scoring and then 7 Wonders scoring follow, each with its own design.

## Goals

- The app opens on a list of games. Choosing Clue opens the Clue tracker, which works as it does now.
- Each game lives in its own package, so adding one doesn't touch the others.
- The app's ID and namespace become `com.lilott8apps.gamemanager`, and its name becomes "Game Manager".

## Not in this step

- Any 7 Wonders or 7 Wonders Duel screens, or list rows for them. A game is listed once it works.
- Changes to Clue's rules, wording or screens, beyond Back returning to the list.
- Moving a saved game over from Clue Validator.
- A new launcher icon, or renaming the GitHub repository or local folder.

## Approaches

1. **One Gradle module, a package per game (picked).** The least build setup. Nothing but convention stops one game from using another's code.
2. **A Gradle module per game.** The build enforces the separation, but each game needs its own build file, which is a lot for an app this size.
3. **An activity per game.** Android handles Back, but each activity repeats the theme and window setup and needs a manifest entry.

## Packages

```text
com.lilott8apps.gamemanager
├── MainActivity, game list
├── ui.theme            shared theme, renamed from ClueValidatorTheme
├── clue                all current Clue code and its tests
├── sevenwondersduel    later
└── sevenwonders        later
```

Files move with `git mv` so their history follows them. The Gradle project name, app name and Android theme name change to match.

## Behavior

- **Choosing a game:** the list shows one row per game. The open game survives rotation and Android restarting the app in the background. A fresh launch shows the list.
- **Back:** Clue's own Back steps stay: it closes an open editor, and goes from another tab to the grid. From the grid, or from new-game setup, Back returns to the list. From the list, it leaves the app.
- **Saving:** Clue saves on every change, as now, in its own file named `clue`. Leaving for the list keeps the game, and choosing Clue again reopens it. Loading and saving move from `MainActivity` into the `clue` package, with the same error messages.

An unfinished setup or suggestion that hasn't been saved is lost on returning to the list.

## What changes for existing installs

Android treats the new ID as a different app. It installs beside Clue Validator, starts with no saved game, and the old app can be uninstalled by hand.

## Checks

- All existing unit and UI tests pass from their new packages.
- One new UI test: open Clue from the list, press Back, and see the list again.
