# Currency Sign

Figma node 1314:74286 (component set, added in 1.0.0). Files: `Currency-Sign.json` (full dump), `Currency-Sign.png` (all
variants). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** the official signs that no font has yet, as pictures: UAE dirham (U+20C3), Saudi riyal (U+20C1) and Omani
rial (U+20C4). Used in a Currency Tile (`Currency-Tile.md`) in chips and lists only. An amount keeps the code: "AED
1,240".

**Properties**
- `Code`: AED (default), SAR, OMR
- `Size`: Regular (default; a 20 x 14 box, for the 40 tile), Small (18 x 12, for the 32 circle)

**Copy exactly**
- One colour, `color/text/primary`, so it follows the theme. The sign is centred in its box and keeps its proportions.
- SVG files: `../../icons/currency/`.
