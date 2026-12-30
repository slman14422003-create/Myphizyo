# Myphizyo motion profile (calm / soft)

Tokens live in `MotionTokens.java`; screen, tab, dialog and sheet transitions live in `res/anim`.

- Durations: fast 220, normal 400, slow 620 ms; screen enter 500 / exit 380; tab enter 380 / exit 280.
- Offsets: screen slide 32, tab slide 20, list item 14 dp; stagger 55 ms; curves are expo-out (0.16, 1, 0.3, 1); menus scale from 0.92 / 0.84 (add-menu 0.6 / 0.5).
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

## Colour
- Default palette is Midnight Emerald: #071D16 / #0E3B2E / #174D38 / #2E7D5B / #5EBE97 / #D6F7E8, day and night.
  Screens, cards, dialogs, pills and chips use vertical or diagonal gradients between these tones.
- `LocalIo` keeps the decrypted patient/program files in memory (checked against length and modified time),
  so screens no longer decrypt and re-parse the file on every visit; JSON is written compact.

- Every palette (Midnight Emerald, Ocean, Forest, Violet, Rose, Graphite, Device) defines its own gradient ramp, day and night:
  `cmBgDeep/cmBgTop/cmBgBottom` for screens and system bars, `cmSurface1-3`, `cmStroke*`, `cmNav*`, `cmHero*` for cards, bars and pills.
  No screen should use a fixed colour for these; use the `?attr/cm...` values.
