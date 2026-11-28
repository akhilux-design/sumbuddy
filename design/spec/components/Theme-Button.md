# Theme Button

Figma node 713:27001 (component set, added in 0.3.3). Files: `Theme-Button.json` (full dump), `Theme-Button.png`
(all variants). The dashed frame in the picture is only Figma's variant container.

**Purpose:** the theme button at the end of the profile row on You, outside the part that opens Account. A tap opens
the bottom sheet "Theme" (Light, Dark, Match the phone, a tick on the chosen one); a choice applies at once and is
remembered. Match the phone is the default.

**Properties**
- `Showing`: Dark (default; the line icon `sun`), Light (the line icon `moon`): sun while Dark is on, moon while
  Light is on.
- `State`: Default (default), Pressed

**Copy exactly**
- A 48 x 48 touch target holding a 40 round button (`Theme`, radius 999, fill `color/bg/surface-raised`) with a 20
  line icon in `color/text/primary`.
- The inner layer is named by its accessible name, "Theme"; the app reads it with the chosen choice ("Theme, Match
  the phone").
- Pressed: while a finger is down, the flat pressed overlay (`color/text/primary` at 10% layer opacity) covers the 40
  circle. No press depth, no colour change of the icon, no haptic.

On the Light board the screens use `Showing=Light`; that is the one meant difference between the Dark and Light trees
of the You screens (`../README.md`).
