# Notice Banner

Figma node 1178:120691 (single component, added in 1.0.0). Files: `Notice-Banner.json` (full dump),
`Notice-Banner.png`.

**Purpose:** the slim note on Home. The look of `Notice-Card.md` in one row; a tap opens the sheet with the whole note.

**Properties**
- None of its own. Icon, title and subtitle are set on the nested `Info Row` (`Info-Row.md`), which is exposed.

**Copy exactly**
- Wrapper: 328 wide, height hugs (99 with a title on two lines), 5 bottom padding (room for the edge).
- `Banner`: row, padding 12, gap 8 (`space/8`), centred vertically, radius 24, fill `color/bg/surface-raised`, stroke
  `color/accent/yellow` 2, edge `DROP_SHADOW(0,5,0,color/accent/yellow-edge)`.
- The Info Row fills the width: the 3D icon, the title (style Title) and the subtitle (Body/M). Then a 24 chevron in
  `color/text/secondary`.
- The whole banner is one button.
