# Known cards and clearer grid design

Status: approved 2026-12-26.

**Why:** at the table, avoid wasting a guess by accident and see at a glance what is left to solve.

## Design

- **Known card:** one in my hand, one whose holder is certain, or one that is certainly the solution.
- **Suggest:** known cards are labelled while picking, whoever is guessing ("Rope · yours", "Dagger · Ann", "Wrench ★"). They stay selectable, since naming your own card can be a bluff. An "Already known" line appears above Save once a known card is picked.
- **History:** the same labels on every guess, using what is known now, so older guesses gain labels.
- **Grid cells:** holds = solid green ✓; doesn't hold = filled gray ✗; unknown = empty with a faint dot; may have shown = dashed amber %.
- **Grid rows:** the solution's row is highlighted; a card with a known holder is dimmed and crossed out; open cards look normal.

Symbols and spoken descriptions carry every state, so nothing relies on color alone.

## Unchanged

Deduction rules and the saved-game format. No new libraries.

## Approaches

1. **Mark while picking and in History (picked):** helps choose a guess and judge it afterwards.
2. Only while picking: no help reading past guesses.
3. Only in History: too late to change the guess.
