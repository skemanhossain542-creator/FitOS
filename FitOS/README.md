# FitOS — Optimised offline Android fitness companion

Built with Kotlin, Jetpack Compose and Room.

## Source-level optimisations in this revision
- Fixed a compile-time issue in the Steps screen call.
- Step sensor events are aggregated in memory and written to Room in batches every 15 seconds, rather than a database read/write per step.
- Daily step totals use an atomic SQLite upsert.
- Workout and body-log tables have indexes for commonly queried fields.
- Rest timer uses Android monotonic elapsed realtime to reduce drift.
- Release builds enable R8 and resource shrinking.
- Android backup is disabled for locally stored fitness records.

## Included
- Minimal-light dashboard and four navigation sections.
- Guided beginner full-body workout with technique cues.
- Manual rep counter and set saving.
- 30/60-second rest timer with vibration.
- Automatic step detection using TYPE_STEP_DETECTOR where supported and permission is granted.
- Local workout, weight and waist history.

## Known limitations
- Step tracking runs only while FitOS is open; background step tracking is not implemented.
- Compatible step detector hardware is required.
- Automatic rep recognition is not implemented; reps are manually counted.
- No calorie estimate, reminder scheduler, export or cloud sync.
- This workout template is not medical treatment for anterior pelvic tilt.

## Build
1. Install Android Studio and JDK 17.
2. Open this folder in Android Studio.
3. Allow Gradle sync; the first build needs internet for dependencies.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Debug APK: app/build/outputs/apk/debug/app-debug.apk.
6. For a smaller release APK, use Generate Signed Bundle / APK and create a signing key.

## Permissions
- ACTIVITY_RECOGNITION: step sensor access on Android 10+.
- VIBRATE: timer feedback.

No internet, location, contacts, camera, microphone or storage permission is requested.

## Performance note
These are source-level optimisations, not a measured performance certification. Test on the target phone for launch time, frame pacing, sensor support and battery use.
