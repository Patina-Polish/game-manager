# Turn order and card counts design

Status: approved 2026-12-26.

**Why:** fewer taps per guess, easier seating, and exact hand sizes when the deal wasn't even.

## Design

- **Next guesser:** a new guess starts with the player after the last guesser, in setup order, or me for the first guess. It can be changed, and until something is entered it follows changes to the history.
- **Turn order:** other players are dragged by a handle, in New game and Edit setup. I stay first, since the order is a circle. Screen readers get Move up and Move down.
- **Cards per player:** each player's number of cards is set exactly, and must add up to 18. It starts as an even deal, so with 4 or 5 players the last few cards have to be given out. Adding or removing a player starts it over.
- **Use who was dealt first:** a checkbox, only when the deal is uneven. It works out the counts from that player and disables setting them. There is no "Not sure" anymore.

## Saved games

The counts are a new optional field, so older saves still load and work as before. Editing the setup of one with an uneven deal asks for the counts or who was dealt first.
