# Picking cards in 7 Wonders Duel

## Why

Tapping the cards you own beats adding up blue cards and guilds by hand.

## Behavior

- The sheet has a "Pick cards" button. It opens a screen where you choose a player, then tap their cards, wonders and progress tokens. A piece has one owner, so tapping one the other player has moves it.
- Picked points are added to what is typed on the same line, and shown under it. So totals can still be typed instead.
- Guilds are worked out from the picked cards of the city with the most of that color, from the wonders picked, or from the coins typed. Each picked guild says what it counted.
- Brown, gray and red cards score nothing themselves, so they are listed only while a guild that counts them is picked.
- A supremacy victory hides the button, since points don't matter.

## Not in this step

Pantheon and Agora pieces. Their points are typed, along with anything they add to Mathematics or the guilds.

## Approaches

1. **Picked plus typed (picked).** Expansion pieces and quick totals both still work. Entering the same card both ways counts it twice, which the line under the field makes visible.
2. **Picked replaces typed.** Can't double count, but leaves nowhere to put an expansion wonder's points.

## Card data

Names, colors and end-game points only: 73 cards, 12 wonders and 10 progress tokens. The points were compared with another open-source implementation, not with the printed cards.
