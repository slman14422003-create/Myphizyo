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

## Splash
- `SplashActivity` has three timelines: full intro (first launch, 2.5 s), quick (returning users, 1.25 s,
  text appears together) and still (reduce motion or system animations off, 0.7 s, no loops).
- The background starts on `bg_deep_1`, the colour the Android 12 system splash shows, then drifts to the theme tint
  in 600 ms; the exit settles it back to `bg_deep_1` while the content rises 12 dp and fades (260 ms).
- `SplashMarkView` draws the "range of motion" mark: a person in a round badge, the arm sweeps up through the
  shoulder joint inside a dashed range arc and a soft sector, the hand glows with one ring pulse, then a gentle idle
  (arm drifts 16 degrees, halo breathes).
- The badge is lighter in light mode (black 62 to 78 %) and unchanged in night mode.

- `Warmup` (started from MainActivity once the first frame is out) loads the add screens' classes, the Material
  transition classes, the "+" menu icons and pre-inflates the add layouts on a low-priority thread, so the first
  visit is as smooth as the next ones. `baseline-prof.txt` + `profileinstaller` compile the app code ahead of time.
