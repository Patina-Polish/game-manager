# Edit setup and solution chances design

Status: approved 2026-12-26.

**Why:** a mis-tapped card in my hand meant starting over and losing every guess. And the grid showed who may hold a card, but not how likely it is to be the solution.

## Design

- **Edit setup:** in the overflow menu. Reuses the New game form for names, seat order, who was dealt first and my hand. The same checks apply before saving. Cancel or Back discards the changes.
- **Seats:** players move with ↑, and their guesses move with them. Retyping a name renames that player. A player who is in a guess can't be removed.
- **Card set:** can't be changed, since the guesses name its cards.
- **Drafts:** saving clears a half-entered guess, since it refers to players by seat.
- **Solution chance:** a ★ column beside each open card's name, counted over every deal that fits. ✗ means it can't be the solution, though its holder is still unknown. Settled cards leave it empty. While entries contradict, it ignores the suspects, like the other chances.

## Unchanged

Deduction rules and the saved-game format. No new libraries.
