# Balance Card

Figma node 21:198 (component set). Full dump: `Balance-Card.json`. Picture: `Balance-Card.png`.

The large summary card: a small upper-case label, a big amount, and a caption under it. Since 1.0.0 it can also hold a
line for the month's income.

## Variants and properties
- Tone (variant): Positive (default), Negative, Neutral.
- State (variant): Default (default), Pressed.
- Income line (variant, since 1.0.0): Inline (default), Stacked. Stacked is drawn for Tone=Positive only.
- Text: Label ("YOU ARE OWED"), Amount ("₹3,450"), Caption ("from 4 friends"), Income ("+₹85,000").
- Show income (on/off, default off): the Income line.

## Copy exactly
- Wrapper: 328 wide, height hugs (145; 195 with the Income line), column, 5 bottom padding (room for the edge), no fill.
- Face: fills the width, height hugs (140), column, padding 20 on all sides, gap 4 (`space/4`), radius 24, content left aligned.
- Label: style Label, upper case. Amount: style Amount/XL. Caption: style Body/M Strong.
- Edge: a drop shadow on the Face with x 0, y 5, blur 0. It is a solid darker band 5 px under the card, not a soft shadow.
- Per Tone:

| Tone | Face fill | Edge (`DROP_SHADOW(0,5,0,...)`) | All three texts |
|---|---|---|---|
| Positive | `color/brand/primary` | `color/brand/edge` | `color/text/on-brand` |
| Negative | `color/accent/pink` | `color/accent/pink-edge` | `color/text/on-brand` |
| Neutral | `color/bg/surface-raised` | `color/edge/neutral` | `color/text/primary` |

- No border on any variant. All variants show the same sample text.
- The 1082 x 533 frame with the dashed outline is only the Figma variant container. Do not build it.

## Income line (since 1.0.0)
- Off in the picture, as it is by default. `02-everyday/00-home` shows it on.
- It sits 12 under the caption: the face's gap of 4 and 8 of space above the line.
- The line: fills the width (288), 38 high, fill `color/bg/surface`, radius 12, padding 12 left and right. "Income" at the
  start in Body/M Strong, `color/text/secondary`; the amount at the end in Amount/M, `color/text/primary`, with its plus.
- `Income line=Stacked`: the amount goes under the word, both at the start, padding 8 and 12, 58 high. Only when the two
  do not fit on one line with 12 between them, at any text size.
- Home's card on the Me side only. Family never shows income.

## Pressed (added 2026-11-20)
- Only a card that opens something presses (Home's spent card). It is the same 3D press as the Primary button.
- Pressed: the wrapper's padding becomes 4 top and 1 bottom (the height stays the same), so the Face sits 4 lower
  (`motion/distance/press`), and the edge becomes `DROP_SHADOW(0,1,0,...)` with the tone's edge colour from the table
  above: a 1 dp lip stays.
- Motion: down with `motion/spring/press`, at least 100 ms pressed, back up with `motion/spring/press-release`;
  `haptic/press` on phones with rich haptics. Screens use `State=Default`; one frame of the Home card draws it pressed.
