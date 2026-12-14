# Myphizyo motion profile (calm / soft)

Tokens live in `MotionTokens.java`; screen, tab, dialog and sheet transitions live in `res/anim`.

- Durations: fast 160, normal 280, slow 420 ms; screen enter 340 / exit 260; tab enter 260 / exit 200.
- Offsets: screen slide 24, tab slide 16, list item 10 dp; menus scale from 0.92 / 0.84 (add-menu 0.6 / 0.5).
- Springs: navigation indicator damping 0.88; press release 0.78; no visible overshoot on cards or buttons.
- Only transform and alpha are animated. `withLayer()` is used on large popup surfaces so the hardware
  layer exists only while the animation runs.
- Reduce motion (app setting) switches screens and sheets to a 100 ms fade and disables staggers;
  system animation scale 0 disables everything.
- Bottom sheets use `Motion.sheet(dialog)`; to add a new sheet call it before `show()`.
