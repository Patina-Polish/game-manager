# Material layout design

Status: approved 2026-12-26.

**Why:** the tracker uses Material 3 components on a bare page. Lay it out like a standard Material app, for quick use at the table mid-game.

## Design

- **Game:** top app bar with the card set as title and New game in an overflow menu. Bottom navigation bar (Grid, Suggest, History) with icons. Back returns to Grid before leaving the app.
- **Suggest and New game:** each section is a Material card. Save/Start is pinned at the bottom.
- **Drafts:** a half-entered suggestion survives switching to another tab. Saving clears it.
- **History:** Delete is a trash icon and still asks for confirmation.

## Unchanged

Wallpaper colors, dark mode, the ✓ / ✗ / dashed % marks, deduction logic, card sets, saved-game format. No new libraries; icons are local vector drawables.

## Approaches

1. **Standard Material layout (picked):** familiar structure, contained in the UI file.
2. Colors and type only: smaller, but leaves the bare layout.
3. Full redesign with separate screens and animations: too much for three views.
