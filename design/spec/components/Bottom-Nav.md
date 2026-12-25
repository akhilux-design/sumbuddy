# Bottom Nav

Figma node 21:183 (component set, five items since 1.0.0). Full dump: `Bottom-Nav.json`. Picture: `Bottom-Nav.png`.

The bottom navigation: a pill-shaped dock with five items (Home, Groups, Add, Activity, You). The open tab is a raised
green pill with its icon and name; the three closed tabs show only an icon, and Add at rest is a plus on a flat circle.

## Variants and properties
- `Active` (variant): Home (default), Groups, Add, Activity, You.
- `Names` (variant): Shown (default), Hidden. Hidden is the icons-alone look: the open tab's pill is a round 48 face with
  its icon, and no name is drawn on any tab.
- No text or swap properties. Names are "Home", "Groups", "Add", "Activity", "You".
- The items are instances, exposed in the instance panel: the open tab is a Bottom Nav Pill (`Bottom-Nav-Pill.md`), Add
  at rest is a Bottom Nav Add (`Bottom-Nav-Add.md`), the others are Bottom Nav Icons (`Bottom-Nav-Icon.md`). Each has
  `State` (Default, Pressed). The layers are named `Tab/Home` to `Tab/You`.

## Which look
- `Names=Shown` when the name of every tab fits with 4 to spare, so the look never changes from tab to tab. Else
  `Names=Hidden` on every tab. At the default text size names need a phone at least 356 wide; at 360 wide they give way
  to the icons from 115% text up. A wide phone keeps them longer.
- Screens at 360 and the default text size use Shown; the largest-text screens use Hidden.

## Copy exactly
- Outer: 360 wide, height hugs (96), padding 16 top, 16 left and right, 8 bottom. No fill.
- Dock: fills the width (328), height hugs (72), radius 999, padding 8 on all sides, fill `color/bg/surface-raised`,
  1.5 border in `color/border/subtle`, clips. Items are spread with space-between and centred vertically.
- Closed tab: 48 x 48, icon frame 24 x 24 centred, icon drawn with a 2 px stroke in `color/text/tertiary`. No name.
- Add at rest: a 48 x 48 slot with a flat 40 circle in `color/bg/inverse` (white in Dark, near-black in Light) and the
  plus (24, 2 px stroke) in `color/text/inverse`. No edge: only the open tab is raised.
- Open tab: a column that hugs, with 5 bottom padding (room for the edge), so it is 53 tall. It holds the Pill.
- Pill: 48 tall, width hugs (Home 96, Groups 106, Add 84, Activity 109, You 81; 48 with Names off), padding 12 on all
  sides, gap 8 (`space/8`), radius 999, fill `color/brand/primary`.
- Pill edge: `DROP_SHADOW(0,5,0,color/brand/edge)`: a solid darker band 5 px under the pill, not a soft shadow.
- Pill content: icon 24 x 24 with a 2 px stroke, then the name in style Body/M Strong, both `color/text/on-brand`.
- Item x positions move per variant because of space-between. Do not hard-code them.
- Larger text: the name may grow, and with it the pill, the dock and the bar, as long as `Names=Shown` holds.
- The 794 x 626 frame with the dashed outline is only the Figma variant container. Do not build it.

## Pressed
- The bar has several press targets, so it has no `State` of its own. Each item carries one; every screen uses
  `State=Default` for all five.
- Open tab pressed: the 3D press, as on Button, without the press haptic (`Bottom-Nav-Pill.md`).
- Closed tab pressed: the flat pressed overlay in a 48 circle (`Bottom-Nav-Icon.md`). Add at rest: `Bottom-Nav-Add.md`.
- A tab change plays the `haptic/selection` tick; the press itself plays no haptic.

## Between two tabs
One pill serves all five tabs. It slides from the old tab to the new one (`../motion.md`, Tab change). What the pill
covers on its way is drawn in `color/text/on-brand`, the rest in its own colour, cut at the pill's edge: icons, the plus
and the name. Over Add the pill covers the plus's circle, so no second plus shows beside it.

## Screen readers
One group of tabs, read in the order drawn. Each item is a tab named "Home", "Groups", "Add", "Activity" or "You", and
the open one is selected. The name is the same in both looks. Every touch target is at least 48 x 48.

Up to 0.4.0 the bar had four items; that set is kept as a record on the Figma page `v0.4.0`.
