# Testing on the owner's Mac (emulator, test Maps key, GPX walk, Maestro)

How to test Yurusaka end to end on an Apple-silicon Mac with the Android emulator, and how a Claude agent can drive
it. Background and sources: `agent-output/research-e2e-gps.md`. Items marked **(unverified)** have not been tried yet.

## 1. What this is for, and what it cannot test

Good for: map and key setup, route search, the walking route line, follow mode camera, the 快走 timer UI, history
screens, and replaying a walk along a GPX track at walking speed.

Cannot be tested here (use a real phone walk, same idea as the device checklist at the end of
`agent-output/review-ccr-branch.md`):

- Screen-off / pocket mode, foreground service survival, Doze and OEM battery saving.
- Real GPS noise, heading/compass behaviour.
- Hearing the TTS voice and feeling the vibration (the emulator can only log that they were requested).
- Battery drain on a one-hour walk.

## 2. One-time setup

1. Install Android Studio (Apple Silicon build): download from developer.android.com/studio, or
   `brew install --cask android-studio`. Open it once and accept the default SDK install.
2. JDK 17: use Android Studio's bundled JBR.
   ```bash
   export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
   export ANDROID_HOME="$HOME/Library/Android/sdk"
   export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
   ```
   Put these lines in `~/.zshrc`, then open a new terminal. Check: `java -version` (17.x) and `adb version`.
3. SDK command-line tools: Android Studio > Settings > Languages & Frameworks > Android SDK > SDK Tools >
   tick "Android SDK Command-line Tools (latest)" and "Android Emulator" > Apply.
4. Create an emulator. It must include **Google Play services** (Maps needs it): choose a "Google Play" or
   "Google APIs" image, never plain "AOSP".
   - GUI: Device Manager > Create Device > Pixel 8 > system image API 36 (or 35) with the Play Store icon, arm64 >
     Finish > Start.
   - CLI:
     ```bash
     sdkmanager "system-images;android-36;google_apis_playstore;arm64-v8a"   # or ...;google_apis;arm64-v8a
     avdmanager create avd -n yurusaka -k "system-images;android-36;google_apis_playstore;arm64-v8a" -d pixel_8
     emulator -avd yurusaka -netdelay none -netspeed full &
     ```
     If the image name is not found, list them: `sdkmanager --list | grep system-images`.
5. Japanese locale and time zone (the app is Japanese only). With the emulator running:
   ```bash
   adb shell settings put global time_zone Asia/Tokyo
   adb shell "setprop persist.sys.locale ja-JP; setprop ctl.restart zygote"   # restarts the UI, wait ~30 s
   ```
   If that does not stick **(unverified)**: Settings > System > Languages > add 日本語 and drag it to the top.
6. Verify: `adb devices` shows `emulator-5554  device`.

## 3. A separate test Maps key

The emulator build is signed with this Mac's debug keystore, so the production key (restricted to the release
SHA-1) will show a grey map. Do not fix that by adding the debug SHA-1 to the production key.

1. Get the Mac's debug SHA-1:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
   ```
   (The keystore appears after the first Android Studio / Gradle debug build.)
2. Google Cloud Console > APIs & Services > Credentials > Create credentials > API key. Name it e.g. `yurusaka-test`.
3. Restrict it: Application restriction = Android apps, package `io.github.nianztianp.yurusaka` + the SHA-1 above;
   API restriction = **Maps SDK for Android** only. (This SDK is free, so cost risk is nil.)
4. Put it in `local.properties` in the repo folder (git-ignored; never commit it, never paste it into chat):
   ```
   MAPS_SDK_API_KEY=<the test key>
   ```
   Check it exists without printing it: `grep -c '^MAPS_SDK_API_KEY=' local.properties`.
5. The Places/Routes key is entered in the app's setup screen, exactly as on the phone (see `docs/API_KEYS.md`).
   Those APIs are billed per request with a free monthly allowance, so a few test walks are fine; use a key with a
   budget alert. Optional: `VALHALLA_URL=` in `local.properties` for the OSM candidate.

## 4. Build and install

```bash
git clone https://github.com/nianztianp/yurusaka.git && cd yurusaka   # skip if already cloned
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant io.github.nianztianp.yurusaka android.permission.ACCESS_FINE_LOCATION
adb shell pm grant io.github.nianztianp.yurusaka android.permission.POST_NOTIFICATIONS
adb shell monkey -p io.github.nianztianp.yurusaka 1      # launch
```

**Warning:** the debug build has the same package name as the release on the owner's phone but a different
signature. Install it only on the emulator. On the real phone it would fail, and the only way around it is to
uninstall the release, which deletes its data.

## 5. Simulating a walk

Note: `adb emu geo fix` takes **longitude first**: `adb emu geo fix <lon> <lat>`.

### a) Emulator window (manual)

"..." (Extended controls) > Location > Routes (or Load GPX/KML) > pick the file > set the speed multiplier > Play.
No script needed.

### b) Command-line replay (agent-friendly)

Save as `scripts/replay_gpx.py` locally (or in the scratch folder; do not commit unless the owner wants it):

```python
#!/usr/bin/env python3
"""Usage: replay_gpx.py walk.gpx [speed_mps=1.4]. Sends one fix per second along the track."""
import math, re, subprocess, sys, time

def points(path):
    txt = open(path, encoding="utf-8").read()
    return [(float(a), float(b)) for a, b in re.findall(r'<trkpt[^>]*lat="([-\d.]+)"[^>]*lon="([-\d.]+)"', txt)]

def dist(p, q):  # metres, small distances
    dy = (q[0] - p[0]) * 111320
    dx = (q[1] - p[1]) * 111320 * math.cos(math.radians(p[0]))
    return math.hypot(dx, dy)

pts = points(sys.argv[1])
speed = float(sys.argv[2]) if len(sys.argv) > 2 else 1.4
for p, q in zip(pts, pts[1:]):
    n = max(1, int(dist(p, q) / speed))          # one fix per second
    for i in range(n):
        lat = p[0] + (q[0] - p[0]) * i / n
        lon = p[1] + (q[1] - p[1]) * i / n
        subprocess.run(["adb", "emu", "geo", "fix", f"{lon:.6f}", f"{lat:.6f}"], check=True, capture_output=True)
        time.sleep(1)
print("done")
```

Run: `python3 replay_gpx.py walk.gpx 1.4` (1.4 m/s normal walk, about 2 for brisk). The script expects `lat` before
`lon` in each `<trkpt>`, as in the sample below. Single fix: `adb emu geo fix 139.6310 35.4488`.

### c) Maestro `setLocation` / `travel`

`setLocation: {latitude, longitude}` is documented for Android API 31+. `travel` (move along points at a speed) is
documented, but Android support is **unverified**: test it once; if it does nothing, use (b).

### Sample track (about 8 points, public streets near 野毛山, Yokohama; made up for testing)

Save as `walk.gpx`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="yurusaka-test" xmlns="http://www.topografix.com/GPX/1/1">
  <trk><name>nogeyama-sample</name><trkseg>
    <trkpt lat="35.4485" lon="139.6310"/>
    <trkpt lat="35.4490" lon="139.6296"/>
    <trkpt lat="35.4497" lon="139.6282"/>
    <trkpt lat="35.4504" lon="139.6270"/>
    <trkpt lat="35.4511" lon="139.6262"/>
    <trkpt lat="35.4518" lon="139.6255"/>
    <trkpt lat="35.4524" lon="139.6249"/>
    <trkpt lat="35.4530" lon="139.6242"/>
  </trkseg></trk>
</gpx>
```

Coordinates are approximate and not checked against the road network; for a realistic test, pick the same start and
goal in the app and use a track exported from that route.

## 6. Maestro

Install (either): `curl -Ls "https://get.maestro.mobile.dev" | bash`, or
`brew tap mobile-dev-inc/tap && brew install mobile-dev-inc/tap/maestro` (the form in the research file;
re-check the current command at docs.maestro.dev if it fails). Verify: `maestro --version`.

`flows/smoke.yaml`:

```yaml
appId: io.github.nianztianp.yurusaka
---
- launchApp:
    clearState: false
- setLocation:
    latitude: 35.4485
    longitude: 139.6310
- extendedWaitUntil:
    visible: ".*"          # replace with a real on-screen text or id of the map screen
    timeout: 20000
- takeScreenshot: map_loaded
```

Run with the emulator up: `maestro test flows/smoke.yaml`. Screenshots land in the current folder (or the
`--test-output-dir`). Maestro sees Compose text; for ids the app would need `testTag` plus
`testTagsAsResourceId` (not done in the app, **unverified** that it is wanted).

## 7. How an agent checks results

```bash
adb exec-out screencap -p > shot.png                        # then view the image
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml    # text/ids on screen
adb logcat -c                                               # clear before a run
adb logcat -d --pid=$(adb shell pidof io.github.nianztianp.yurusaka)     # only this app
adb logcat -d | grep -i -E "Authorization failure|Maps|yurusaka|AndroidRuntime"
```

The app's log tag is not standardised; filter by pid as above. Crash log: `AndroidRuntime` lines. For TTS and
vibration, the app does not log cues today, so the emulator run can only check the UI, not that a cue fired.

## 8. How a Claude agent drives the Mac

1. The owner starts the emulator (section 2) and leaves it running, then either:
   - opens Claude Code in a terminal on the Mac, in the repo folder; or
   - attaches the Mac (the repo folder) to the Claude session, so shell commands run on the Mac.
2. The agent runs sections 4 to 7: build, install, replay the GPX, screenshot, logcat, Maestro.
3. Nothing secret goes into chat. Keys stay in `local.properties` and the app's own setup screen; the agent checks
   presence only (`grep -c`) and never prints values.
4. The agent reports what it saw (screenshots, log lines) and lists what still needs the real-phone walk.

## 9. Troubleshooting

- **Grey map** (logcat: `Authorization failure`): the key is missing from `local.properties`, the package name is
  not exactly `io.github.nianztianp.yurusaka`, the SHA-1 is not this Mac's debug SHA-1, or "Maps SDK for Android" is
  not enabled. Fix, then rebuild (`./gradlew assembleDebug`) and reinstall.
- **Map or sign-in errors, no Play services**: the emulator image is AOSP. Recreate it with a Google APIs or
  Google Play image.
- **`adb devices` empty**: start the emulator first; `adb kill-server && adb start-server`; check `adb` is on PATH.
  Unauthorized/offline: restart the emulator.
- **Location permission prompt blocks the flow**: use the `pm grant` lines in section 4, or tap 許可 once.
- **No location updates**: send one fix (`adb emu geo fix 139.6310 35.4488`) and check Settings > Location is on.
- **Gradle 429 from Maven Central**: retry later or use a mirror init script in `~/.gradle/init.d/` (not in the repo).
- **JDK mismatch** (`Unsupported class file`, `JAVA_HOME`): `echo $JAVA_HOME` must point to the Android Studio JBR
  (17); run `./gradlew --stop` and retry.
- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`**: a build with another signature is already installed on the emulator;
  `adb uninstall io.github.nianztianp.yurusaka` (emulator only) and install again.
