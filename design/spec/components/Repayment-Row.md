# Repayment Row

Figma node 1036:207 (component, added in 0.4.0, merged 5 Dec 2026; in `Block/Repayment Row` `1085:20099` of the
Components grid). Files: `Repayment-Row.json` (full dump), `Repayment-Row.png`.

**Purpose:** one repayment under PAID BACK on a loan page (`03-getting-paid-back` 48, 50, 61).

**Properties**
- `Amount` (text, default "₹2,000")
- `Subtitle` (text, default "16 Nov · from SMS · HDFC Bank ••4521"; by hand "1 Nov · by hand")

**Copy exactly**
- 328 wide, hugs its height (84 with a two-line subtitle); row, padding 12 top, bottom and left, 0 right, gap 12
  (`space/12`), radius 16, fill `color/bg/surface`, items centred.
- Icon bubble 44 x 44, radius 12, fill `color/bg/surface-raised`, 3D `Icon/cash` at 30 x 30.
- Text column (fills the width, gap 2): Amount (`Amount/M`, `color/text/primary`), Subtitle (`Caption`,
  `color/text/secondary`).
- At the end the text action "Remove": `Button` style in `color/text/brand`, padding 0 / 12, a fixed 48 high touch
  target. It asks first (`03-getting-paid-back/61`).
- TalkBack: "₹2,000, 16 Nov, from SMS", with the action "Remove this repayment".
