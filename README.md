# Workout Unlock

An unlock requirement for [Curbox](https://github.com/nethical6/curbox): before Curbox opens a
blocked app, you do a short workout in front of your phone's camera. The camera watches your
movement, counts the reps, and only tells Curbox to unlock once every rep is done.

Everything is checked on the phone. There is no account, and no video is saved or uploaded.

<p>
  <img src="docs/screenshots/home.png" width="200" alt="Home screen with a saved workout and the Curbox connection status">
  <img src="docs/screenshots/builder.png" width="200" alt="Workout builder with push-ups and squats">
  <img src="docs/screenshots/setup.png" width="200" alt="Setup panel showing where to place the phone for squats">
  <img src="docs/screenshots/workout.png" width="200" alt="Workout screen with the rep counter and range meter">
</p>

## How it works

1. You build a workout in this app, for example 10 push-ups then 15 squats.
2. The app adds it to Curbox as an unlock requirement called "Workout: 10 push-ups + 15 squats".
3. In Curbox, you pick that requirement for a blocker group.
4. When you open a blocked app, Curbox sends you here. You prop the phone up, step back, and
   do the reps. A counter and spoken counts follow along.
5. When the last rep is done, Curbox unlocks. If you give up or run out of time, it stays locked.

## Exercises

| Exercise | Counts | Default (range) | Camera view |
| --- | --- | --- | --- |
| Squats | reps | 15 (5 to 100) | Front or side, whole body |
| Push-ups | reps | 10 (5 to 100) | Side, phone on the floor |
| Jumping jacks | reps | 30 (10 to 200) | Front, whole body |
| Lunges | reps | 12 (2 to 100) | Front or side, whole body |
| High knees | each knee | 30 (10 to 200) | Front, hips and knees |
| Sit-ups | reps | 15 (5 to 100) | Side, phone on the floor |
| Burpees | reps | 6 (2 to 50) | Side, whole body |
| Overhead press | reps | 15 (5 to 100) | Front, upper body only (works at a desk) |
| Mountain climbers | each knee | 30 (10 to 200) | Side, phone on the floor |
| Plank | seconds held | 45 s (15 to 300 s) | Side, phone on the floor |

Each exercise starts with a short setup card: where to put the phone, a looping stick-figure
demo, and the position to start from.

### What counts as a rep

A rep only counts when you go from the start position through the full range and back.
The app says why when one doesn't count. It checks for the usual shortcuts:

- **Half reps.** Stopping short gives "Go lower." or "Press all the way up." and no count.
- **Rushing.** Reps faster than a controlled pace are rejected.
- **Leaving the frame.** If the camera loses you mid-rep, that rep doesn't count.
- **Bad form.** Squats need your chest up. Push-ups and planks need a straight body line, not
  sagging or piked hips. Lying flat on the floor is not a plank or a push-up.
- **Look-alike moves.** Squats need both feet on the floor, so leg raises don't pass. Lunges
  need a real split stance. Burpees need a plank on the floor and hands overhead at the top.
  Overhead presses need both arms locked out. High knees and mountain climbers must alternate legs.
- **Plank breaks.** The plank clock only runs while your form is right, and pauses when it breaks.

## Setup

You need Curbox with API version 3 or later, and a phone with a camera.

1. Install Workout Unlock from the [latest release](https://github.com/curbox-app/workout-unlock/releases/latest)
   and open it.
2. Tap **Allow access**. Curbox asks you to approve the app. If both the regular and debug
   builds of Curbox are installed, you choose one first.
3. Tap **New workout**, build one, and tap **Save and add to Curbox**.
4. In Curbox, open the blocker group you want to guard, then **Warning Screen Configuration**.
5. Choose **Require effort to unlock**, then **Require another app**, and pick your workout.

**Don't put Workout Unlock itself in a blocker.** If you do, Curbox can't open it to check your workout.

Use **Try it** on a workout, or any tile under **Try an exercise**, to practise without Curbox.
Practice never unlocks anything.

## Workouts

- **Pick exercises:** up to 4 exercises in a fixed order, each with its own count. There are
  presets to start from.
- **Surprise me:** choose a pool of exercises and a level. Easy is 1 exercise, Medium 2, Hard 3,
  each at its default count. New exercises are drawn every time Curbox asks, so you can't plan
  around it.

There is a 10-second rest between exercises. Curbox gives a requirement 10 minutes to finish,
so the builder refuses workouts estimated at more than 9 minutes, warns above 6, and the
workout screen shows the time left.

Removing a workout also removes it from Curbox (if the app is connected at the time). A blocker
group that still points to it stays locked. Make the same workout again (same exercises, same counts) and it works again, because a
workout's ID comes from its content.

## Privacy

- Camera frames are analysed on the phone by ML Kit's bundled pose model. They are never saved
  and never sent anywhere. The pose model ships inside the app rather than being downloaded.
- The app stores only its own settings, your saved workouts and a history of finished workouts
  (when, how many reps of what, how long). The history is capped at 500 entries and powers the
  weekly stats.
- The app itself makes no network requests. The ML Kit library declares internet access and,
  per Google's ML Kit terms, may send Google anonymous metrics about how the API performs. It
  doesn't send images.
- Curbox's approval screen grants access to Curbox's whole API. This app only uses it to add,
  remove and list its own unlock requirements.

## Building

Requirements: Android Studio with JDK 17 or newer, and Android SDK platform 37.

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests, no device needed
./gradlew lintDebug
```

The app targets SDK 36 and runs on Android 7.0 (API 24) and up.

The debug APK is about 65 MB because ML Kit's native libraries are included for every CPU
architecture. An App Bundle, or `abiFilters`, brings that down for release.

### Releases

Every push to `main` runs [the release workflow](.github/workflows/release.yml). It runs the
unit tests, builds an APK signed with the project's key, and publishes it as a GitHub release
tagged `v1.0.<run number>`. The release notes list the APK's SHA-256 and the signing
certificate's fingerprint, so you can check a download.

To set up signing and push, run this in a terminal:

```sh
scripts/release.sh --keystore path/to/release.jks
```

It asks for the keystore password and which key to sign with, checks them on your machine,
and stores them as encrypted Actions secrets on the repo. Then it commits (after asking) and
pushes. After the first time, `scripts/release.sh` on its own just commits and pushes.
`--update-signing` replaces the key, and `--dry-run` checks everything without uploading,
committing or pushing. It needs git, the [GitHub CLI](https://cli.github.com) and a JDK.

Keep the keystore backed up. Android only installs an update that is signed with the same key
as the installed app.

The workflow reads the secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`. A local `assembleRelease` is unsigned unless you
set `SIGNING_STORE_FILE` and the three password and alias variables yourself.

### Tests

There are 34 JVM tests. They cover workout IDs and labels, the rep-counting state machine, and
simulated movement for every exercise. The simulations build synthetic skeletons that do clean
reps alongside the common cheats (half reps, sagging push-ups, leg raises instead of squats,
lying flat instead of planking) and check what gets counted and what the app tells you.

On an emulator you can click through every screen, but no reps get counted, because there's no
person in front of the virtual camera. Rep counting needs a real device.

## Project layout

```
.github/workflows/release.yml   Signed release for every push to main
scripts/release.sh              Sets up release signing and pushes
app/src/main/
├── aidl/neth/iecal/curbox/api/   Curbox's AIDL interface, copied unchanged from Curbox
└── java/neth/iecal/curboxworkoutunlock/
    ├── curbox/      Connecting to Curbox: discovery, approval, registering requirements
    ├── data/        Local storage for settings, workouts and history
    ├── pose/        Skeleton smoothing, one analyzer per exercise, rep and hold counters
    ├── workout/     Exercise catalogue, workout plans and IDs, the workout engine
    └── ui/
        ├── home/        Home screen and workout builder
        ├── workout/     Camera, live overlay, coach voice, and the check/practice activities
        ├── components/  LED digits, stick-figure demos, icons
        └── theme/
```

Rep thresholds live in two places: each exercise's `RepSpec` in `workout/Exercise.kt`, and its
angle and distance measurements in `pose/Analyzers.kt`.

## How it talks to Curbox

This section is for developers. Curbox's API document has the full contract.

- The app binds Curbox's API service and asks for approval with `REQUEST_PERMISSION`,
  launched for a result so Curbox can verify which app is asking. The Curbox install you
  connect is remembered. It's the only one used, and the only caller accepted.
- Each workout is registered with `REGISTER_UNLOCK_CONDITION`, pointing at
  `CheckWorkoutActivity`. Whenever it connects to Curbox, the app compares its workouts with
  Curbox's `UNLOCK_CONDITIONS` list and shows **Add back to Curbox** on any that are missing,
  for example after Curbox's data was cleared.
- Workout IDs encode the whole workout. `wk1.pu10.sq15` means 10 push-ups then 15 squats.
  `wk1.rnd.m.sq.pu.pl` means Medium surprise from squats, push-ups and plank. The label is
  generated from the ID, so registering the same workout twice is harmless, which matters
  because Curbox refuses to change an existing ID's label. Exercise codes (`sq`, `pu`, `jj`,
  `lu`, `hk`, `su`, `bp`, `op`, `mc`, `pl`) must never be changed or reused.
- When Curbox launches `CheckWorkoutActivity`, the result is `RESULT_CANCELED` unless:
  - the action is `CHECK_UNLOCK_CONDITION`,
  - the caller, as reported by Android rather than read from the intent, is the connected Curbox,
  - the condition ID is well formed and the workout still exists in this app,
  - there is a `request_id` of 1 to 100 characters,
  - and every exercise was finished on camera.

  Only then does it return `RESULT_OK` with the same `request_id`, once.
- Surprise workouts pick their exercises with `SecureRandom` when the check starts.

## Limitations

- A camera can be fooled by a video of someone exercising held up to it. Surprise workouts make
  that harder, but this is a speed bump, not a lock.
- Pose detection needs decent light and, for most exercises, your whole body in frame. Keep other
  people out of view; it follows one person.
- The thresholds come from body geometry and the simulations above, not from testing on many
  people. Expect to adjust a few for real-world use.
- There's no wall sit: to a camera it looks the same as sitting on a chair.

## Credits

- Pose detection by [ML Kit](https://developers.google.com/ml-kit/vision/pose-detection), camera
  by [CameraX](https://developer.android.com/media/camera/camerax).
- [Barlow](https://github.com/jpt/barlow) and Barlow Condensed by Jeremy Tribby, under the SIL Open
  Font License 1.1, bundled in `app/src/main/res/font`.
- Volume and camera-switch icons from Material Icons, under the Apache License 2.0.
