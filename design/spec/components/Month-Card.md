# Month Card

Figma node 682:25627 (component set, added in 0.3.3; the Income line since 1.0.0). Files: `Month-Card.json` (full dump), `Month-Card.png` (all
states). The dashed frame in the picture is only Figma's variant container.

**Purpose:** the card at the top of Your month and Family month (Month view): a month stepper, a divider and the
month's total. It took the place of the two Stat Tiles ("This month", "Last month"). The card scrolls with the list.

**Properties**
- `Month` (text, default "November 2026")
- `Hint` (text, default "This month") and `Show hint` (on/off, default on): "This month" or "Last month", otherwise
  hidden. The stepper stays 44 high when the hint is hidden.
- `Label` (text, default "Spent"; drawn in capitals, "FAMILY SPENT" on Family month), `Amount` (text, default
  "₹18,240"), `Count` (text, default "42 expenses")
- `State`: Default, Newest month (Next leads nowhere), First month (Previous leads nowhere), Only month (both)
- Since 1.0.0: `Show income` (on/off, default off), `Income` (text, default "+₹85,000") and `Income line`: Row
  (default) or Stacked (drawn for Newest month only)

**Copy exactly**
- Card: 328 wide, column, padding 16 (20 at the bottom), gap 16, radius 24, fill `color/bg/surface`.
- Stepper (296 x 44): a round 40 Previous and Next button, each with a 48 touch target, with the month name
  (Heading/M) and the hint (Caption) centred between them.
- A button that leads nowhere is a flat 1.5 ring in `color/edge/neutral` with a `color/text/tertiary` chevron and no
  raised face, so the state is shown by shape, not colour alone.
- Divider: 1 high, `color/border/subtle`.
- Below it, centred: Label (Label style), Amount (Amount/L), Count (Body/M).
- Income line (when `Show income` is on; off in the picture): 16 under the count, 296 x 38, fill
  `color/bg/surface-raised`, radius 12, padding 8 and 12. "Income" at the start in Body/M Strong, `color/text/secondary`;
  the amount at the end in Amount/M, `color/text/primary`, with its plus. The card is then 247 high instead of 193.
  `Income line=Stacked`: the amount goes 2 under the word, both at the start, 60 high; only when the two do not fit on
  one line (the largest text, long amounts).
- The line is on Your month only. Family month never shows income.
- Swiping the card sideways changes the month as the buttons do (`../motion.md`, the screen spring).

Screens: `02-everyday/18-month-view` and its states, `06-family/27-month-view-family` and `29`.
