# Person Choice

Figma node 1037:137458 (component set, added in 0.4.0, merged 5 Dec 2026; in `Block/Person Choice` `1085:20069` of
the Components grid). Files: `Person-Choice.json` (full dump), `Person-Choice.png` (both states). The dashed frame in
the picture is only Figma's variant container.

**Purpose:** one person in the PEOPLE list of Lent to a friend (`02-everyday` 254 to 259) and Add a loan / Edit loan
(`03-getting-paid-back` 65 to 75). Built from Option Card: the same face, border, radio and edge, with an Avatar in
place of the icon bubble.

**Properties**
- `Name` (text, default "Priya")
- `Subtitle` (text, default "Matches the name on the payment"; also "₹6,500 still to come back", "Paid back
  everything", "From your groups")
- `Selected`: False (default), True
- The nested Avatar carries the person's colour and initial (`Color=…, Type=Initial`).

**Copy exactly**
- 328 wide; a column with 5 bottom padding (room for the edge), holding the Face.
- Face: row, padding 12 top and bottom, 16 left and right, gap 12 (`space/12`), radius 16, items centred.
  - Not selected: fill `color/bg/surface`, 1.5 stroke `color/border/subtle`, radio a 24 ring (2 stroke
    `color/border/subtle`).
  - Selected: fill `color/brand/soft`, 2 stroke `color/brand/primary`, the edge `DROP_SHADOW(0,5,0,color/brand/edge)`,
    radio filled `color/brand/primary` with a 10 dot in `color/text/on-brand`.
- Avatar 40, then the text column (fills the width, gap 2): Name (`Title`, `color/text/primary`), Subtitle
  (`Caption`, `color/text/secondary`), then the radio.
- Selected is shown by the filled radio, the ring and the raised edge, never by colour alone. TalkBack: "Priya,
  matches the name on the payment, selected" or "not selected".
