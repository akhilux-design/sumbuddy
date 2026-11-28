# Scope Picker

Figma node 715:26955 (component set, added in 0.3.3; it sits in `Block/Top Bar` after Top Bar Action). Files:
`Scope-Picker.json` (full dump), `Scope-Picker.png` (both scopes). The dashed frame in the picture is only Figma's
variant container.

**Purpose:** who the statistics are for, at the right of the Statistics top bar (it takes the Top Bar's Action slot).
A tap opens the bottom sheet "Show statistics for" (Me, Family, each group and friend, a tick on the chosen one). Left
out when Me is the only choice.

**Properties**
- `Label` (text, default "Me")
- `Scope`: Me (default; the `user` line icon and "Me"), Shared (the `users` line icon and the name: "Family", a group's
  name or a friend's name)

**Copy exactly**
- A pill 40 high, row, gap 8, padding 8 top and bottom, 8 right, 12 left, radius 999, fill
  `color/bg/surface-raised`, a 1.5 ring `color/border/subtle`.
- The 20 line icon, the Label (Body/M Strong, `color/text/primary`) and a 24 chevron down.
- A name longer than 112 is cut with an ellipsis.
- The 64 high top bar gives it a 48 touch target.

Screens: Statistics (`02-everyday/211` and its states), the sheet on `212`.
