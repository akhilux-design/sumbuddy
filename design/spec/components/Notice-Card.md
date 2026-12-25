# Notice Card

Figma node 1174:96412 (single component, added in 1.0.0). Files: `Notice-Card.json` (full dump), `Notice-Card.png`.

**Purpose:** the yellow card for something the person should know: a tag, a title, a few words, up to two rows that open
something, and a button. The same look as the Auto-tracking tip on `02-everyday/02`. The slim form for Home is
`Notice-Banner.md`.

**Properties**
- `Title` (text, default "Fewer SMS for small payments"), `Body` (text)
- `Rows` (on/off, default on): the two rows. `Row 1 chevron`, `Row 2 chevron` (on/off, default on): off for a row that
  is done.
- `Got it` (on/off, default on)
- Nested instances: `Tag` (`Tag.md`, Tone=Yellow), two `Info Row` (`Info-Row.md`), `Got it` (`Button.md`)

**Copy exactly**
- Wrapper: 328 wide, height hugs, 5 bottom padding (room for the edge). `Card`: column, padding 16, gap 12
  (`space/12`), radius 24, fill `color/bg/surface-raised`, stroke `color/accent/yellow` 2.
- Edge: `DROP_SHADOW(0,5,0,color/accent/yellow-edge)`.
- `Text`: gap 4; title Heading/M `color/text/primary`, body Body/M `color/text/secondary`.
- `Rows`: gap 12. Each row is one button: the Info Row (icon bubble on `color/bg/on-raised`, not on the card's own
  colour) and a 24 chevron in `color/text/secondary`.
- `Got it`: Button Secondary Medium, full width, face `color/bg/on-raised`, so it does not take the colour of the card.
- Screen readers read the tag, the title, then the body; each row is a button.
- In use (`04-you/93`, `94`, `96`, `98`) it holds the Gmail and Outlook tips, with the rows and Got it off.
