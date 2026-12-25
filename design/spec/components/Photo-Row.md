# Photo Row

Figma node 1219:45584 (component set, added in 1.0.0). Files: `Photo-Row.json` (full dump), `Photo-Row.png` (both
variants). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** the row on Add expense that takes a photo or picks one, and then shows it.

**Properties**
- `Title` (text, default "Fill in from a photo"), `Subtitle` (text, default "Best with a bill or price tag")
- `Photo`: None (default), In
- `Icon` (instance swap, default `Icon/camera`, Style=3D), for Photo=None
- `Thumb` (instance swap, default a `Sample-Photo.md`), for Photo=In: the photo itself in the app
- `Show chevron` (on/off, default on)

**Copy exactly**
- 328 wide, 68 high, row, padding 12, gap 8 (`space/8`), radius 16, fill `color/bg/surface` (on a sheet
  `color/bg/on-raised`). No stroke, no edge. The whole row is one button.
- Photo=None: the 3D icon (30) in a 44 bubble, radius 12, fill `color/bg/surface-raised`.
- Photo=In: a 44 x 44 thumbnail, radius 12, cropped to its centre.
- 12 after it: Title (style Title, `color/text/primary`) and, 2 under it, Subtitle (Body/M, `color/text/secondary`). The
  text fills the width and wraps; the row grows with it.
- Chevron: 24, 2 px stroke, `color/text/secondary`.
