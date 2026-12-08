# NandhiApp 3D splash animation with logo sound (4.0 s)

Same picture, timing and sound as `nandhiapp_splash.mp4` (1080x1920, 4.0 s).

| Time (s)  | Sound         | Animation                                                  |
|-----------|---------------|------------------------------------------------------------|
| 0.05-1.55 | Bull bellow   | Red N + horns zoom out from large into place (3D, glowing) |
| 1.60-2.80 | Ferrari rev   | Car zooms in from behind and fits inside the logo          |
| 2.80-3.30 | Rev peak      | Impact pulse, white bull's-eye shapes open                 |
| 2.85-3.95 | Rev fades     | 3D name wipes in, red line, light sweep, tagline           |

Total animation length = sound length = 4.0 s.

## THE SOUND (important: use exactly this file)
Use the **.wav** in the app. It is a lossless copy of your uploaded mp3, cut to exactly 4.000 s,
so it plays identically on every phone and cannot be re-compressed.

- Android: `android/res/raw/nandhi_logo_sound.wav`  (the ONLY file in res/raw with this name)
- Flutter: `flutter/assets/audio/nandhi_logo_sound.wav`
- `alt-sound-format/` has the mp3 versions if a store or tool needs mp3. Do not put them
  next to the wav (Android reports duplicate resources).
- `SOUND_CHECKSUMS.txt` lets your developer confirm the files were not changed:
  run `sha256sum` on the file in the app and compare.
- If your app still sounds different, check these in order:
  1. Is the app really using `nandhi_logo_sound.wav` (not an old/other sound in res/raw or assets)?
  2. Is another sound or video audio also playing at the same time?
  3. Is the phone volume (media volume) up? Silent mode may mute it.
  4. Is the picture ahead of or behind the sound? Change `ANIMATION_DELAY_MS`
     (Kotlin) or `animationDelay` (Flutter) at the top of the file.
- `nandhiapp_splash.mp4` is the reference: the app should sound the same as this video.

## Kotlin (Jetpack Compose)
1. `android/res/drawable-nodpi/*` -> `app/src/main/res/drawable-nodpi/`
2. `android/res/raw/nandhi_logo_sound.wav` -> `app/src/main/res/raw/`
3. Add `android/NandhiSplashScreen.kt`, change the `package` line (import your `R` if needed).
4. Show it first in `setContent { ... }` (example in the file header).
5. Optional: `android/res/values/themes_snippet.xml` for a dark native launch screen.

## Flutter
1. `flutter/assets/*` -> your project's `assets/`
2. Add the entries from `flutter/pubspec_snippet.yaml`, run `flutter pub get`.
3. Add `flutter/lib/nandhi_splash_screen.dart` and use it as your first screen.

## Notes
- Not compiled or run on a device yet. Test once on a real phone; check sound start and timing.
- Blur on the zooming layers works on Android 12+ (API 31+); older phones skip the blur only.
- The 3D look (bevel, chrome, glow) is built into the PNG layers, so the code stays simple.
