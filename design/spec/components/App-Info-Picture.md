# App Info Picture

Figma node 1185:16148 (single component, added in 1.0.0). Files: `App-Info-Picture.json` (full dump),
`App-Info-Picture.png`.

**Purpose:** a small picture of the top of Android's App info page, for the "One more step" screens (`01-onboarding/20`
to `24`, `04-you/101` and `102`): the three dots ringed, and under them the menu item "Allow restricted settings" with
the pointer.

**Copy exactly**
- 244 x 76, column, padding 4 and 8, gap 4, radius 16, fill `color/bg/surface-raised`.
- "App info" in Body/M Strong at the start; at the end a 32 circle, fill `color/brand/soft`, ring
  `color/brand/primary` 2, with three 4 dots in `color/text/primary`.
- Under it, at the end: the menu item, 32 high, radius 12, fill `color/bg/on-raised`, ring `color/brand/primary` 2,
  its words in Body/M Strong, then `Icon/pointer` (Style=3D, 20).
- Decorative: screen readers skip it, the words on the screen say the same.
