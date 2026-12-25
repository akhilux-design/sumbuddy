# Bottom Nav Add

Figma node 1376:77460 (component set, added in 1.0.0). Files: `Bottom-Nav-Add.json` (full dump), `Bottom-Nav-Add.png`
(both states). The dashed frame in the picture is only Figma's variant container.

**Purpose:** the plus in the middle of the Bottom Nav (`Bottom-Nav.md`) while another tab is open. When Add is open the
bar draws a Bottom Nav Pill with `Tab=Add` in its place.

**Properties**
- `State`: Default (default), Pressed

**Copy exactly**
- A 48 x 48 slot (the touch target), padding 4, children centred.
- `Face`: a 40 circle (radius 999), fill `color/bg/inverse`: white in Dark, near-black in Light. Flat, with no stroke
  and no edge.
- The plus: 24 x 24, 2 px stroke, `color/text/inverse`.

**Pressed:** a 48 circle of `color/text/primary` at 10% behind the face, so a ring 4 wide shows round it, and a 40 circle
of `color/text/inverse` at 10% over the face and under the plus. It fades as the overlay of `Bottom-Nav-Icon.md` does.
Screens always use `State=Default`.

**Screen readers:** "Add", a tab. It is the only filled circle of the bar, so it is not known by colour alone.
