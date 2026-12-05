# Loan Status

Figma node 1036:35 (component set, added in 0.4.0, merged 5 Dec 2026; in `Block/Loan Status` `1085:20054` of the
Components grid). Files: `Loan-Status.json` (full dump), `Loan-Status.png` (all three states). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** the state of one loan, in words and an icon: on the loan header (`03-getting-paid-back` 47 to 52), inside
Loan Row, and above the buttons of Money received (`03-getting-paid-back` 77, 81 to 83). Used in place of the Tag
wherever a loan's state is shown.

**Properties**
- `Status`: Not repaid (default), Part repaid, Repaid

**Copy exactly**
- Row, hugs its content: padding 4 top and bottom, 8 left, 12 right; gap 4 (`space/4`); radius 8; height 24.
- A 16 x 16 line icon, then the label in the `Label` style, shown in UPPERCASE (16 high).
- Not repaid: `Icon/clock`, fill `color/accent/yellow`, icon and label `color/text/on-brand`.
- Part repaid: `Icon/half`, fill `color/accent/blue-soft`, icon and label `color/text/info`.
- Repaid: `Icon/check-circle`, fill `color/brand/soft`, icon and label `color/text/brand`.
- The word and the icon carry the state; the colour only adds to it. TalkBack reads the words.
