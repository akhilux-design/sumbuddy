# Loan Row

Figma node 1036:206 (component set, added in 0.4.0, merged 5 Dec 2026; in `Block/Loan Row` `1085:20084` of the
Components grid). Files: `Loan-Row.json` (full dump), `Loan-Row.png` (all six variants: Default on top, Pressed
below). The dashed frame in the picture is only Figma's variant container.

**Purpose:** one loan in the LOANS list of a person page (`03-getting-paid-back` 42 to 45). A tap opens the loan page.

**Properties**
- `Title` (text, default "Bike repair"): the loan's note, or "Loan" when it has none. Wraps to two lines at most.
- `Subtitle` (text, default "12 Nov · HDFC Bank ••4521"): the day, then "by hand" or the account.
- `Amount` (text, default "₹5,000")
- `Status`: Not repaid (default), Part repaid, Repaid (the nested Loan Status)
- `State`: Default (default), Pressed

**Copy exactly**
- 328 wide, hugs its height (84 with a two-line subtitle); row, padding 12, gap 12 (`space/12`), radius 16, fill
  `color/bg/surface`, items centred.
- Icon bubble 44 x 44, radius 12, fill `color/bg/surface-raised`, the 3D `Icon/cash` at 30 x 30 in the middle.
- Text column (fills the width, gap 2): Title (`Title`, `color/text/primary`), Subtitle (`Caption`,
  `color/text/secondary`).
- End column (hugs, gap 4, right aligned): Amount (`Amount/M`, `color/text/primary`), then the Loan Status.
- Pressed adds one layer on top, `Pressed overlay`: a rectangle the size of the row, radius 16, absolute (stretches
  with the row), fill `color/text/primary` at 10% layer opacity, as Balance Row and Expense Row. Nothing else changes.
  Added on 5 Dec with the export (the Pressed variants were drawn equal to Default).
- TalkBack: "Bike repair, 12 Nov, ₹5,000, ₹3,000 still out".

**Large text** (QR6; `Loan-Row-large-text.png`, the example `1085:20387` beside the set, 300 wide, with its note
`1085:20358`)
- When the Loan Status beside the text would leave the text column narrower than six times the title's font size (96
  at the normal size), at a large font size or on a narrow phone, the status leaves the end column and sits under the
  title and subtitle, 8 below them, at their start.
- The amount stays in the end column, centred on the text. Nothing else changes.
