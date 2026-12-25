# Segmented Toggle (full width)

Figma node 1217:45546 (component set, added in 1.0.0; it sits in `Block/Segmented Toggle`). Files:
`Segmented-Toggle-full-width.json` (full dump), `Segmented-Toggle-full-width.png` (all states). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** a two-way switch with two equal sides, as wide as its column: Lent | Borrowed on Lent and borrowed and on
the forms of a loan, Expense | Income on the Add tab.

**Properties**
- `Left` (text, default "Lent"), `Right` (text, default "Borrowed")
- `Selected`: Left (default), Right
- `State`: Default (default), Disabled

**Copy exactly**
- 328 wide on a 360 screen (it fills its column), 44 high, padding 4, radius 999, fill `color/bg/surface-raised`, ring
  `color/border/subtle` 1.5: the same track, pill and 5 px edge as `Segmented-Toggle.md`.
- Each side is half of the inside (158.5). The chosen side is the raised pill in `color/brand/primary` with
  `color/text/on-brand` text; the other is flat with `color/text/secondary` text. Labels are Body/M Strong.
- Each half is one touch target, 48 high in the app.

**Disabled** (the side cannot change, for example on a loan made from a payment): the chosen side is flat, fill
`color/bg/on-raised`, with a 16 lock before the word (gap 4) and the word in `color/text/secondary`; the other word is
`color/text/tertiary`. The screen says why on the line under the toggle.
