# Shortcut Icon/Add expense

Figma node 1175:97137 (single component, added in 1.0.0). Files: `Shortcut-Icon-Add-expense.json` (full dump),
`Shortcut-Icon-Add-expense.png`.

**Purpose:** the icon of the launcher shortcut "Add expense" (`04-you/85`), the source of `ic_shortcut_add`.

**Copy exactly**
- An adaptive icon on a 108 dp canvas. The launcher shows the middle 72 dp in its own mask, so nothing outside it
  counts.
- Background layer: the launcher icon's green, `color/brand/edge` in Light (`green/800`, #0A622D), in both themes. The
  component is fixed to Light for this.
- Foreground layer: the plus of `Icon/plus` (Style=Line) at 1.5 times, 36 dp, stroke 3, round caps, white, centred.
