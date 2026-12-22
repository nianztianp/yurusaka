# CLAUDE.md

ゆる坂マップ (Yurusaka, `io.github.nianztianp.yurusaka`): an open-source (GPL-3.0-or-later) Android map app for Japan that finds walking
routes with fewer hills (国土地理院 DEM slopes, Google walking alternatives, detours, optional Valhalla/OSM candidate)
and does brisk-walk exercise (快走). Japanese UI only. Users bring their own Google key for Places/Routes; the Maps SDK
key built into official releases is restricted to "Maps SDK for Android" (free).

## Stack

Kotlin, Jetpack Compose + Material 3, Hilt, Room (version 1), DataStore, OkHttp + kotlinx.serialization, Coil,
Maps Compose. `minSdk 33`, compile/target 36. Versions: `gradle/libs.versions.toml`.

## Build and test

- `./gradlew testDebugUnitTest assembleDebug`; pure logic only (no SDK): `./gradlew -p tools/jvm-check test`.
- Android SDK: `scripts/setup-sdk.sh` if `sdk.dir` is missing. Maven Central 429 in cloud containers: use a mirror
  init script in `~/.gradle/init.d/` (not in the repo).
- Keys for your own build go in `local.properties` (`MAPS_SDK_API_KEY`, `GOOGLE_MAPS_API_KEY`, `VALHALLA_URL`). Never
  print or commit them.

## Layout

- `app/src/main/kotlin/io/github/nianztianp/yurusaka/`: `ui/` (Compose), `core/` (pure logic, no Android imports),
  `data/` (REST clients, Room, DataStore), `platform/` (handoff URLs, location, crash log, updater), `service/` (快走
  pocket mode: `BriskRunner` + location foreground service), `di/`.
- `docs/`: `ARCHITECTURE.md`, `UI.md`, `ROUTE_SEARCH.md` (contributor docs), `API_KEYS.md` (user guide), `HILLS.md`, `BRISK_WALK.md` (design logs).

## Hard rules

- **Google content is never persisted except the place id** (Google Maps Platform terms). Everything written to Room,
  DataStore, export files or CSV goes through `core/places/PlaceStorage` (strip on write, `PlaceHydrator` /
  `PlaceResolver` re-fetch in memory on read). Route results (Google or Valhalla) are memory only.
- **No transit routing.** Long walks get the 「電車・バスで行く」 handoff card (`TransitSuggest`, setting in 設定).
  NAVITIME and other paid transit APIs are out of scope.
- **Valhalla is off unless the user sets a URL** (public servers ask apps not to hard-code it). Keep ≤ 1 request/s,
  the User-Agent, and 「© OpenStreetMap contributors」 wherever an OSM route is shown.
- Credits: 「標高: 国土地理院（標高タイルを加工）」 wherever slopes are shown; Google attribution comes from the map.
- Without the user's Google key, search and routes are not shown (the map shows the setup card).
- All UI strings are Japanese, in `res/values/strings.xml` only (`ResourcesPolicyTest`).
- Room changes need a migration in `YurusakaDatabase.MIGRATIONS` and the exported schema. No destructive fallback.
- New bottom panels with a list use `ui/common/ResizableSheet`.
- Never commit keys, passwords, keystores or APKs. This repository is public.
- License: GPL-3.0-or-later (`LICENSE`), with a section 7 permission for Google Play services (`NOTICE.md`); name and
  icon: `TRADEMARKS.md`. Contributions come with the grant in `CONTRIBUTING.md`, so the owner can relicense: keep new
  runtime dependencies permissive (Apache/MIT/BSD), not GPL/AGPL/LGPL. Their notices appear automatically in
  設定 → オープンソースライセンス (AboutLibraries plugin).

## Releases

Bump `versionName` in `app/build.gradle.kts` (versionCode is derived) and merge to `main`: `.github/workflows/release.yml`
builds, signs (repository secrets) and publishes the GitHub Release that the in-app updater installs. Work goes through
a branch and a pull request; CI (`ci.yml`) must pass.

**Test channel:** `develop` is the integration branch and PRs target it. Every push to `develop` builds a signed APK
and publishes a GitHub **pre-release** `v<x.y.z>-dev.<run>` (`.github/workflows/preview.yml`; only the newest 5 are
kept). Only phones with 設定 → アプリの更新 → 「テスト版を受け取る」 on are offered them; public users stay on stable.
The first PR into `develop` after a stable release bumps `versionName` (preview CI fails while `v<versionName>` is
already a stable release). A stable release = PR `develop` → `main` with the final `versionName`; `release.yml` then
publishes it. Previews and the final share one `versionCode`; the updater orders them by name (`VersionOrder`).

## Read when relevant

- `docs/ARCHITECTURE.md`: before adding a screen, repository, table or DAO, touching keys or storage, or moving logic between layers.
- `docs/UI.md`: before changing the map screen, floating buttons, route panel, date-time dialog, endpoint picker, Back handling or route history.
- `docs/ROUTE_SEARCH.md`: before touching 「ルート沿いで探す」 (search along the walking route, 経由する, follow-mode strip).
- `docs/HILLS.md`: before touching slopes, route choice, detours, the Valhalla candidate or the 「この坂を迂回」 card.
- `docs/BRISK_WALK.md`: before touching 快走 (interval / time challenge) or its history screen.
- `docs/API_KEYS.md`: before changing the key setup screen, the key guide, or the key restrictions it describes.
- `docs/TESTING_ON_MAC.md`: before end-to-end testing on the owner's Mac (emulator, test Maps key, GPX walk simulation, Maestro).

## Picking the next task

Open GitHub issues are the backlog. Roadmap issue #24 gives the order: take the first unchecked item without the
`needs-decision` label, one issue per PR (into `develop`) with `Closes #N` in the PR description, then tick it in the roadmap checklist.
