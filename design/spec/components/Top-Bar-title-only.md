# Top Bar (title only)

Figma node 1376:78095 (single component, added in 1.0.0; it sits in `Block/Top Bar`). Files: `Top-Bar-title-only.json`
(full dump), `Top-Bar-title-only.png`.

**Purpose:** the top bar of the Add tab. Add is a tab, so there is nothing to go back to: no Back and no action.

**Properties**
- `Title` (text, default "Add expense"; "Add income" on the Income side)

**Copy exactly**
- 360 wide, 48 high, padding 12 top and bottom, 16 left and right. No fill, border or edge, as `Top-Bar.md`.
- Title: fills the width (328), left aligned, Heading/M, `color/text/primary`. At larger text the bar grows with it.
- The title is a heading for screen readers.
