# Known cards and clearer grid design

Status: approved 2026-12-26.

**Why:** at the table, avoid wasting a guess by accident and see at a glance what is left to solve.

## Design

- **Known card:** one in my hand, one whose holder is certain, or one that is certainly the solution.
- **Suggest:** cards with a known holder are solid yellow while picking, whoever is guessing, with a small badge for the holder ("Me" or the shortest distinct initials), since the holder decides how far around the table a guess travels. The solution is green with ★. Picked cards and players have a thick outline and, unless known, a solid contrasting fill. They stay selectable, since naming your own card can be a bluff. An "Already known" line with full names appears above Save once a known card is picked.
- **History:** full labels ("Rope · yours", "Dagger · Ann", "Wrench ★") on every guess, using what is known now, so older guesses gain labels.
- **Grid cells:** has it = ○ circle; doesn't = ✗; unknown = faint dot; may have shown = dashed amber %.
- **Grid rows:** the solution's row is solid green; a card with a known holder has its name dimmed and crossed out; open cards look normal. Green only ever means "this is the solution" (a green ✓ for holders read as "pick this").
- **New deductions:** saving or editing a guess shows a message listing holders and solution cards it let us work out, but not cards simply shown to me. It stays until dismissed or the tab changes.

Symbols and spoken descriptions carry every state, so nothing relies on color alone.

## Unchanged

Deduction rules and the saved-game format. No new libraries.

## Approaches

1. **Mark while picking and in History (picked):** helps choose a guess and judge it afterwards.
2. Only while picking: no help reading past guesses.
3. Only in History: too late to change the guess.
