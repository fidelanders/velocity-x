# VelocityX - Need-for-Speed style upgrade

Branch: `nfs-upgrade` (one commit on top of `main`).

## Run it
1. Open this folder in Android Studio (File > Open), wait for Gradle sync.
2. If sync asks for a `.env`, copy `.env.example` to `.env`.
3. Pick a phone/emulator and press Run.
4. Tests: `./gradlew testDebugUnitTest`

## New in this build
- Drift handling (handbrake DRIFT button, brake-in-corner, flick), drift score that banks on exit
- 6-speed gearbox, nitro, slipstream
- 3-2-1-GO countdown; tap gas on the last beat for a perfect launch
- 5 AI rivals in Circuit Sprint with live race position
- 4.4-6 km tracks (about 70-90 s races), chunked road streaming
- Per-circuit atmosphere: golden hour / night / blue hour / dusk, neon glow, headlights
- Tyre smoke, skid marks, sparks, nitro flames, speed streaks, light flares
- Drift-aware camera, smooth interpolation, 24-bit depth buffer
- Rewritten procedural audio (engine, turbo, squeal, wind, beeps)

Saved best times were reset (new key `best_time_v2_*`) because tracks are longer.
