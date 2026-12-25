# Currency Tile

Figma node 1199:118938 (component set, added in 1.0.0). Files: `Currency-Tile.json` (full dump), `Currency-Tile.png`
(all variants). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** the mark of a currency in a list row or a chip. Never a flag.

**Properties**
- `Mark` (text, default "$"): the sign, or the code where a currency has no sign of its own ("CHF")
- `Size`: Regular (default), Small
- `On`: Card (default), Raised, Brand. What the tile lies on: a card, a sheet or chip, a chosen chip. Card is drawn
  only for Regular, Brand only for Small.
- `Sign`: Text (default), Drawn. Drawn holds a `Currency-Sign.md` in place of the text.

**Copy exactly**
- Regular: a 40 square, radius 12; mark in Heading/M. Small: a 32 circle; mark in Body/M Strong. The mark is centred,
  `color/text/primary`.
- Fill: Card `color/bg/surface-raised`, Raised `color/bg/on-raised`, Brand `color/brand/soft`. No stroke, no edge.
- A typed mark of three or more characters makes the small circle a pill of the same height.
- Decorative: screen readers skip it, the row or chip names the currency.
