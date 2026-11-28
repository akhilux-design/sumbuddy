# Icon Tile

Figma node 629:2222 (component set, added in 0.3.3). Files: `Icon-Tile.json` (full dump), `Icon-Tile.png` (both
states). The dashed frame in the picture is only Figma's variant container.

**Purpose:** one choice in the icon picker of New category and Edit category.

**Properties**
- `Icon` (instance swap, default `Icon/heart`, Style=3D)
- `Selected`: False (default), True

**Copy exactly**
- 56 x 56 (five tiles and four 12 gaps fill the 328 column), radius 16, fill `color/bg/surface`, a 32 x 32 3D icon
  in the middle.
- Selected is shown three ways: a 2 px `color/brand/primary` ring, the raised fill, and a 20 x 20 check badge on the
  top right corner, so it never rests on colour alone.
- For screen readers the tile is a radio button named after the icon.

Screens: New category (`04-you/41` to `46`) and Edit category (`04-you/37`).
