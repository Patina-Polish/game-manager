# 7 Wonders and 7 Wonders Duel scoring

## Why

Replace the paper score pad and the arithmetic at the end of a game, whichever expansions were played.

## Goals

- Two new rows on the game list: 7 Wonders Duel and 7 Wonders.
- Enter each category's total. The app works out coins, science symbols, Grand Temples, the ranking and tie-breakers.
- Expansions add their own lines: Pantheon and Agora for Duel; Leaders, Cities, Armada and Edifice for 7 Wonders.
- The current game is saved on every change, including an unfinished setup.

## Not in this step

Past games, team play, picking individual cards, and 7 Wonders Architects (a separate game).

## Approaches

1. **Smart score pad (picked).** Quick, needs only the scoring rules, and covers every expansion. Players add up their own blue cards, guilds and so on.
2. **Pick every card.** The app adds everything up, but no complete, checked card list was found, and entry is slow.
3. **Plain pad.** Only adds up what is typed, so science stays manual.

## Rules

**7 Wonders**, 3 to 7 players. 8 are allowed with Cities or Armada, but not with Edifice, which has pawns for 7.

- Coins: 1 point per 3. Most coins breaks a tie; if still tied, the victory is shared.
- Science: the square of each symbol's count, plus 7 per set of three different symbols (10 with Aristotle). "Any" symbols go wherever they score most.
- Debt from Cities is subtracted. The Edifice line includes its own debt tokens, so it can be negative, as can military and naval conflict.

**Duel**, 2 players.

- Coins: 1 point per 3. Military: 0, 2, 5 or 10 for the player the pawn favors. Grand Temples: 5, 12 or 21 for 1, 2 or 3.
- Most blue-card points breaks a tie; if still tied, the victory is shared.
- A military, scientific or (with Agora) political supremacy wins outright, whatever the points.

## Behavior

- Setup (names, expansions), then the score sheet, then results. Back from results returns to the sheet; Back from the others returns to the list.
- Setup can be reopened without losing scores. A player with scores can't be removed. Unticking an expansion hides its lines and stops counting them, but keeps what was entered.
- A new game keeps the names and expansions.

## Build order

1. Move saving and Clue's shared screen parts out of the `clue` package.
2. Ranking, in `scoring`, with tests. Shared score screens.
3. `sevenwondersduel`: rules with tests, then its screen and list row.
4. `sevenwonders`: the same.
5. UI test for each game, from the list to the results.
