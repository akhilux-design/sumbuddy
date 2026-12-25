# Android QS Tile

Figma node 1178:121411 (component set, added in 1.0.0). Files: `Android-QS-Tile.json` (full dump),
`Android-QS-Tile.png` (both states). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** Android's own Quick Settings tile, drawn in our tokens for the flow (`04-you/84` and `86`). **Not built by
the app:** Android draws it from the tile's label, subtitle and icon (`ic_tile_add`, the plus of `Icon/plus`).

**Properties**
- `Label` (text, default "Add expense"), `Subtitle` (text, default "SumBuddy"), `Icon` (instance swap, default
  `Icon/plus`, Style=Line)
- `Chevron` (on/off, default off): Android 16 draws it on a tile that opens an app
- `State`: Inactive (default), Active

**As drawn**
- 160 x 72, row, padding 16, gap 8, radius 24. Inactive: fill `color/bg/surface-raised`, label
  `color/text/primary`, subtitle `color/text/secondary`. Active: fill `color/brand/primary`, all in
  `color/text/on-brand`.
