# Bar Chart

Figma node 642:7596 (component set, added in 0.3.3). Files: `Bar-Chart.json` (full dump), `Bar-Chart.png` (all
buckets). The dashed frame in the picture is only Figma's variant container.

**Purpose:** the Time view of Statistics: spending per day, week or month as vertical bars.

**Properties**
- `Buckets`: Days (default), Weeks, Months

**Copy exactly**
- 296 wide (the inside of a card), column, gap 6: `Plot` (296 x 148: a 38 high lane for the label over a 110 high
  plot) and `Axis` (18 high).
- Each bucket has a track (`color/bg/surface-raised`) and, when something was spent, a bar (`color/brand/primary`)
  with fully round ends. A bucket with nothing, or still to come, is the empty track. Bars are 6 wide for days, 16
  for weeks and months.
- The dashed line (`color/text/primary`, 1.5, dash 4 4) is the average for one bucket.
- One bar is chosen: at first the tallest, then the one tapped or dragged to. It is marked by the label above it
  (amount in Body/M Strong, date in Caption) and the leader line, not by colour.
- Axis: first, middle and last label when there are more than 12 bars, else one per bar; Caption,
  `color/text/secondary`.
- Each bar is read out as "date, amount"; its touch area is the full-height slot of the bar, and dragging across the
  chart moves the label. `02-everyday/217` (a bar chosen) and `219` (more than a year) use a detached copy so the
  label can move.

Screens: `02-everyday/216` to `219` (Statistics, Time).
