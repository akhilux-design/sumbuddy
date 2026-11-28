# Segmented Toggle (three)

Figma node 642:7377 (component set, added in 0.3.3; it sits in `Block/Segmented Toggle` under `Segmented Toggle`).
Files: `Segmented-Toggle-three.json` (full dump), `Segmented-Toggle-three.png` (all choices). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** a Segmented Toggle with three equal sides: Category | People | Time on Statistics.

**Properties**
- `First` (text, default "Category"), `Second` (text, default "People"), `Third` (text, default "Time")
- `Selected`: First (default), Second, Third

**Copy exactly**
- As wide as its column (328 on a 360 screen), 44 high, row, padding 4, radius 999, fill
  `color/bg/surface-raised`, ring `color/border/subtle`: the same track, pill and 5 px edge as `Segmented-Toggle.md`.
- Each side is a third of the width (105.7). The chosen side is the raised pill with on-brand text; the others are flat
  with secondary text, so the state is shape and weight, not colour alone.
- Each third is one touch target, 48 high in the app.
