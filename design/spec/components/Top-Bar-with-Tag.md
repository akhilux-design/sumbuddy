# Top Bar with Tag

Figma node 1200:30649 (single component, added in 1.0.0; it sits in `Block/Top Bar`). Files: `Top-Bar-with-Tag.json`
(full dump), `Top-Bar-with-Tag.png`.

**Purpose:** the Top Bar with the currency under the title, while another currency than rupees is open: Your month,
Statistics, Lent and borrowed, and Review payments. In rupees these screens use the plain `Top-Bar.md`.

**Properties**
- `Title` (text, default "Your month")
- `Show action` (on/off, default on)
- Nested instances: `Back` (`Top-Bar-Back.md`), `Tag` (`Tag.md`, Tone=Neutral, its `Label` is the code, "USD") and
  `Action` (`Top-Bar-Action.md`)

**Copy exactly**
- As the Top Bar, 80 high instead of 64: padding 12 and 16, gap 12, children centred vertically, no fill.
- `Title and tag`: a column that fills the remaining width, gap 4 (`space/4`): the title (Heading/M, 24 high) and the
  Tag (24 high, it hugs its code).
- Screen readers read the title with the currency's name: "Your month, US dollars".
