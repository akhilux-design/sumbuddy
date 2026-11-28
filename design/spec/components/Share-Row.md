# Share Row

Figma node 642:7455 (component set, added in 0.3.3). Files: `Share-Row.json` (full dump), `Share-Row.png` (both
leadings). The dashed frame in the picture is only Figma's variant container.

**Purpose:** an Expense Row with a bar of the share under it: one category, person, group or account in Statistics.

**Properties**
- `Title` (text, default "Rent and bills"), `Subtitle` (text, default "2 expenses")
- `Amount` (text, default "₹8,000"), `Percent` (text, default "44%")
- `Icon` (instance swap, default `Icon/home`, Style=3D)
- `Leading`: Icon (default; a 44 icon bubble), Avatar (an Avatar 40)

**Copy exactly**
- 328 wide, column, padding 12, gap 8 (`space/8`), radius 16, fill `color/bg/surface`.
- `Top` (304 x 44, row, gap 12, `space/12`): the leading, Title and Subtitle, then Amount (Amount/M) and Percent
  (Caption, `color/text/secondary`).
- `Bar`: an 8 high pill, track `color/bg/surface-raised`, fill `color/brand/primary`. The fill is the share of the 304
  wide track; in Figma it is set with the Bar's right padding (304 x (1 - share)).
- The amount and the percent are always text; the bar only repeats them. The whole row is one touch target.

Screens: Statistics, Category and People views (`02-everyday/211` and the states after it).
