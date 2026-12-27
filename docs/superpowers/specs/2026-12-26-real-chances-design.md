# Real chances design

Status: approved 2026-12-26.

**Why:** the grid's percentages answered "which card was shown that time?" but read as "does this player have the card?". When a player keeps disproving guesses that share a card, the grid stayed at 33% while the real chance climbed to about 85%.

## Design

- **Chance:** the share of all possible deals in which the player has the card, counted exactly. Shown only where a disproof points at the card; other open cells keep their dot. Kept within 1–99%.
- **Proof by counting:** a card that is somewhere in every possible deal is a certain fact, like any other.
- **Setup:** all cards are dealt out, so with 4 or 5 players some get one more. Ask "Who was dealt the first card?" only then, and allow "Not sure", which counts every way the extras could fall. The hand must be a size the deal allows.
- **Contradictions:** counting also catches entries no deal fits. Those get a general message plus the suspects. While entries contradict, chances ignore the suspects.
- **History:** lists the cards that may have been shown, without percentages, so it can't disagree with the grid.
- **Structure:** Knowledge gives one numbered entry per suggestion (what it tells us, whether it is a suspect). Game replaces and removes suggestions by the number people see.

## Saved games

The first-dealt player is a new optional field, so older saves still load, as "Not sure". If an older save's hand fits no even deal, hand sizes are ignored rather than reported as a mistake, since the hand can't be edited.

## Approaches

1. **Count every deal exactly (picked):** always right, and also proves facts. Fast enough because cards are placed one at a time and equivalent positions are merged.
2. Sample random deals: simpler, but numbers would wobble and nothing could be proved.
3. Combine the shares with a formula: smallest, but ignores hand sizes and how clues interact.
