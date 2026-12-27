# Recommended guesses and setup colors design

Status: approved 2026-12-26.

**Why:** the grid shows what is known, but not which guess would settle the most. And the setup screen was all one gray.

## Recommended guesses

- **Where:** in Suggest, below Rooms, for my own new guesses only. The top three in the picked room, or in any room until one is picked. Tapping one fills it in.
- **Ranking:** by how much of what is unknown about the solution the answer should clear up on average, shown as a %. It counts who would answer, which card they would show, and that nobody might.
- **Bluffs:** my own and known cards are included, since they can isolate the card in question.
- **Left out:** what a guess gives away to the others.
- **How:** each guess is tried on the same 4,000 random deals that fit, off the main thread. Counting exactly would take hundreds of full counts. The grid's chances stay exact.

## Setup

- Each section has its own soft tint, with matching headings and selected chips. The colors avoid the green, yellow, amber and red that mean something in the game.
- A row being dragged has a solid background.
