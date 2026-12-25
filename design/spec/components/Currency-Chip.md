# Currency Chip

Figma node 1199:118952 (component set, added in 1.0.0). Files: `Currency-Chip.json` (full dump), `Currency-Chip.png`
(all variants). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** one choice of the currency row on Add expense and Add income, when the phone holds more than one currency.

**Properties**
- `Code` (text, default "USD")
- `Selected`: False (default), True
- `Sign`: True (default), False. False for a currency with no sign of its own (CHF): the code alone, once.
- Nested: `Currency Tile` (`Currency-Tile.md`, Small). A currency with a drawn sign (AED, SAR, OMR) has it at
  `Sign=Drawn`.

**Copy exactly**
- 40 high, radius 999, gap 8 (`space/8`), padding 4 with a tile and 16 at the end; without a tile 16 on both sides.
- Not chosen: fill `color/bg/surface-raised`, ring `color/border/subtle` 1.5, code in Body/M Strong,
  `color/text/primary`, tile on `color/bg/on-raised`.
- Chosen: fill `color/brand/primary`, no ring, code in `color/text/on-brand`, tile on `color/brand/soft`. No tick, and
  the width stays the same.
- The label and the prefix of the amount name the currency too, and screen readers say "selected", so the choice is
  never shown by colour alone.
