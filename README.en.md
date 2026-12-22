<img src="docs/icon/icon-512.png" width="96">

**English** | [日本語](README.md)

# Yurusaka (ゆる坂マップ)

**An Android map app for Japan that finds walking routes with fewer hills.** Also made for brisk-walking exercise.
The app's interface is Japanese only.

- 🟥 **See the hills**: uphill stretches of a walking route are drawn orange/red, steep downhill purple (elevation data
  from GSI, the Geospatial Information Authority of Japan).
- 🔀 **Avoid the hills**: besides Google's alternatives, the app looks for detours around a hill and lets you pick
  "no slope" / "no steep slope" routes. Tap a red slope for "avoid this slope".
- 🏃 **Brisk walking (快走)**: interval walking (3 min fast / 3 min slow) or a time challenge; hill stretches are left
  out of the target. History stays on the device.
- 🧭 **Walking navigation**: heading-up mode, remaining time.
- 🚃 **Trains and buses**: not routed by this app. When the walk is long (default: more than 20 min) the app offers to
  open the trip in Google Maps or Yahoo!乗換案内.
- 🔎 Place search, nearby search, search along the route, saved places, lists, tabs.

> 🤖 **This app is vibe coded.** Almost all of the code was written in conversation with an AI (Anthropic's Claude),
> not typed and reviewed line by line by a person. It passes 700+ automated tests, but expect rough edges.

> ⚠️ **Beta.** Slopes are estimated from ground elevation; footbridges, stairs and underpasses can be wrong. Don't look
> at your phone while walking.

## What you need

| Item | Required? | Used for |
|---|---|---|
| Android 13+ | yes | |
| **Your own Google Maps Platform API key** | **yes** (search, routes) | Places API (New) and Routes API. Personal use normally stays in the free tier (a billing account is required). |
| URL of a Valhalla (OpenStreetMap) routing server | optional | One more hill-aware route candidate from OpenStreetMap data. |

The map itself uses a key built into the app (map display only, free), so the map works without your key.

**How to get the key: [docs/API_KEYS.md](docs/API_KEYS.md).** The first-run screen walks you through it too.

## Install

1. Download `yurusaka-<version>.apk` from [Releases](../../releases/latest)
2. Allow installing from unknown sources and install it
3. Enter your API key on the first-run screen

Later updates install from inside the app (設定 → アプリの更新).

### Official builds

Official builds are published **only by nianztianp**, in this repository's [Releases](../../releases) (a Google Play
link will be added here if it is published there). The official package name (applicationId) is
**`io.github.nianztianp.yurusaka`**; anything with another package name is not the official app.

## Build it yourself

```sh
echo "sdk.dir=/path/to/android-sdk" > local.properties   # Android SDK, platform 36
echo "GOOGLE_MAPS_API_KEY=AIza..." >> local.properties     # optional: your key for the map and for search
./gradlew testDebugUnitTest assembleDebug
```

Pure logic without the Android SDK: `./gradlew -p tools/jvm-check test`

## Data and privacy

No account, no ads, no analytics, no crash reporting. Saved places, history and walk records stay on the device.
Google places are stored as **place IDs only**; names and addresses are fetched again when shown (Google Maps Platform
terms). Permissions: location (current position, follow mode, brisk walk), vibration, notifications and a location
foreground service (only while a brisk walk runs, so it keeps timing with the screen off), wake lock (the walk's timer),
installing updates. No background location permission. See the [privacy policy](PRIVACY.md) and [terms](TERMS.md) (Japanese, with an English summary).

## Credits

- Maps, places and walking routes: Google ([Google Maps/Google Earth Additional Terms of Service](https://maps.google.com/help/terms_maps/), [Google Privacy Policy](https://policies.google.com/privacy))
- Elevation: processed from GSI tiles (地理院タイル, 標高タイル), [Geospatial Information Authority of Japan](https://maps.gsi.go.jp/development/ichiran.html)
- OpenStreetMap routes (if enabled): © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (ODbL), [Valhalla](https://github.com/valhalla/valhalla)

## License

**Open source.** License: [GNU GPL v3](LICENSE) or later (SPDX: `GPL-3.0-or-later`).

- ✅ Free to read, modify, build, use and distribute.
- 🔁 If you distribute a modified version (on an app store too), **publish its source code under the GPL v3** as well.
- Combining it with Google Play services (Maps SDK) is allowed by an additional permission ([NOTICE.md](NOTICE.md)).
- The name "ゆる坂マップ" / "Yurusaka" and the icon are not licensed: forks must change the name, icon and applicationId
  ([TRADEMARKS.md](TRADEMARKS.md)).
- Bundled libraries keep their own licenses (mostly Apache-2.0), listed in the app under 設定 → オープンソースライセンス
  ([NOTICE.md](NOTICE.md)).

## Contributing

Issues and pull requests are welcome, in Japanese or English. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. The code map is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/UI.md](docs/UI.md) and [docs/ROUTE_SEARCH.md](docs/ROUTE_SEARCH.md). Report
security problems privately as described in [SECURITY.md](SECURITY.md).

This is a hobby project maintained in spare time; replies may take a while.
