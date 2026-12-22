# Architecture

Reference for the package layout, data flow, local storage and the rules that shape them. The short rules live in
`CLAUDE.md`; the screens are described in `UI.md`, the walking-route features in `HILLS.md`, `BRISK_WALK.md` and
`ROUTE_SEARCH.md`.

## Package layout

Root: `app/src/main/kotlin/io/github/nianztianp/yurusaka/`

| Package | Contents |
|---|---|
| `ui/map` | Map screen, `MapViewModel`, `PinCard` (long-press pin), the no-key card, map extensions, `MapRequests` (a shared place name that needs the map in front) |
| `ui/search` | Nearby keyword panel, search box, place sheet, result cards, search errors |
| `ui/route` | Route panel, endpoint picker, route card sheet, follow banner, 快走 UI, 「この坂を迂回」 card, date-time dialog, route history list, Google Maps WebView screen, `RouteController` / `RouteViewModel` / `RouteState` |
| `ui/route/along` | 「ルート沿いで探す」 panel, bar, results sheet / strip, markers; its state holder is `ui/route/AlongRouteController` |
| `ui/tabs` | Browser-style tab bar and `TabsViewModel` (tab state, nearby panel, sheet, route per tab) |
| `ui/myplaces`, `ui/saved` | My places (homes, labelled places, pinned chips) and the saved screen (favorites, history, lists) |
| `ui/settings` | Settings, backup (export / import), request log and licenses screens and view models |
| `ui/setup` | `SetupScreen`: the 「はじめに」 screen (Google key, optional Valhalla URL) |
| `ui/update` | In-app updater UI |
| `ui/common`, `ui/theme` | `ResizableSheet`, `KeyboardBack.kt` (Back handling), form dialog helper, theme |
| `ui/YurusakaNavHost.kt` | Navigation graph and destinations (see `UI.md`) |
| `core/model` | Provider-independent models: `Place`, `PlaceRef`, `Route`, `RouteRequest`, `RouteHistory`, `SlopeProfile`, `UserData` |
| `core/i18n` | `AppLanguage` (API `languageCode=ja`, `regionCode=JP`), `LocaleEnforcer` |
| `core/tabs` | `TabState`, `TabsModel`, tab JSON for Room, tab titles, result snapshots |
| `core/search` | Nearby query parser, ranking, walking estimate, anchors, picker merge, shared-text parsing |
| `core/places` | `PlaceStorage` and `PlaceHydrator` (see "Google content is not stored"), home picker, my-places ordering |
| `core/sync`, `core/export` | Last-write-wins merge and row codecs (used when importing a backup), one-file JSON export, lists CSV |
| `core/route` | `RouteRequestHandler` (hook for route requests per tab), `TripKey`, time helpers |
| `core/route/walk` | Walking logic: slopes (`Slope`, `DemTiles`, `ElevationSource`, the Tobler time model `SlopePace`), route choice (`WalkChoice`, `WalkPlanner`, `WalkAvoid`), 「この坂を迂回」 (`HillDetour`), 快走 (`BriskWalk`, `BriskVoice`, `BriskHistory`), follow mode (`FollowProgress`, `Heading`, `HeadingUp`, `WalkEta`, `WalkInstructionText`), `ManualVia`, `TransitSuggest`, polyline codec and geometry |
| `core/route/along` | 「ルート沿いで探す」 pure logic: `DetourLevel`, `DetourMath` / `DetourEstimate`, `AlongCandidates` / `AlongRanking`, `PolylineSimplifier`, `KeywordSet`, `StopOrdering` / `ViaStop`, `RouteSlicer`, `AlongStaleness` |
| `core/update` | Version-name comparison for the updater (`VersionOrder`: stable and `-dev.N`) |
| `data/google` | Places (New) and Routes (walking) REST clients, field masks, session tokens, API-key headers, mappers, `PlaceResolver` |
| `data/valhalla` | Optional Valhalla (OpenStreetMap) walking client and mapper |
| `data/elevation` | `GsiElevation`: 国土地理院 elevation tiles (PNG) to heights, disk and memory cache; binds `core/route/walk/ElevationSource` |
| `data/local` | Room database, DAOs, repositories (tabs, user data, route settings, 快走 records), DataStore settings, `ApiKeyProvider`, `SecretCipher` |
| `data/sync` | `UserDataTransfer` and `LocalSyncCollections`: backup export / import over the local tables (no server) |
| `data/netlog` | OkHttp interceptor writing the request log to Room (secrets masked) |
| `data/update` | `UpdateManager` and the GitHub Releases client |
| `platform/gmaps` | Google Maps URL builders and launcher, route request URLs, handoff planner (`MapsHandoffs`) |
| `platform/links` | Yahoo!乗換案内 and Tabelog URL builders, `YahooHandoffs`, app links |
| `platform/location`, `platform/crash` | Fused location provider, local crash log |
| `platform/haptics` | `BriskVibrator` for 快走 |
| `platform/voice` | `BriskSpeaker`: 快走 voice cues (TextToSpeech, ja-JP) |
| `platform/update` | `ApkInstaller` (package installer session for the updater) |
| `service` | 快走 pocket mode: `BriskRunner` (app-scoped singleton that runs the live walk: session, arrival, ticker, fixes, cues, saving), `BriskWalkService` (location foreground service + notification, `BriskNotifications`), `BriskForeground` (starts / stops it) |
| `di` | Hilt modules (`AppModule`, `RouteModule`, qualifiers) |

Pure logic (`core/*`, the URL builders in `platform/*`, the clients and mappers in `data/*` that have no Android
imports) is also compiled by `tools/jvm-check`. When adding pure logic, put it in `core/` without Android imports and
add a test under `app/src/test` so the JVM check picks it up (`./gradlew -p tools/jvm-check test`, no SDK needed). A
file that is not under one of the `include` patterns in `tools/jvm-check/build.gradle.kts` is not built there.

## Data flow

1. Compose screens observe Hilt-injected `ViewModel`s. Screens hold no business logic.
2. ViewModels call repositories and controllers: `PlacesRepository` (search, autocomplete, details, text search along a
   route), `RouteController` (walking routes through `RoutesApi`, optional Valhalla candidate, elevation),
   `AlongRouteController`, `TabRepository`, `UserDataRepository`. In follow mode `RouteController.walkFrom` re-routes
   from the live position.
3. Repositories call the REST clients (OkHttp + kotlinx.serialization). `GoogleApiHeadersInterceptor` adds the user's
   key; `ApiKeyProvider.current` is read on every request, so a key entered in 設定 takes effect without a restart.
4. `RequestLogInterceptor` records each outgoing request in Room (`request_log`, newest 500 kept,
   `REQUEST_LOG_MAX_ENTRIES`). Keys and tokens are masked when written (`ParamMasker`) and again when shown. A request
   tagged `RequestLogBodyOptOut` is logged without its body.
5. Route requests go through `RouteRequestHandler` (implemented by `RouteController`, bound in `di/RouteModule`). A route
   is searched only for the visible tab, never for background tabs: Routes requests are billed. A time edit never
   triggers a request (`TripKey` is start and goal only).
6. Elevation comes from 国土地理院 tiles (`GsiElevation`, no key). Valhalla is called only when the user set a URL, at
   most one request per second, with the app's User-Agent (`ValhallaApi.userAgent`).

## Google content is not stored

Google Maps Platform terms allow storing the place id only. The rule is enforced in one place, `core/places/PlaceStorage`:

* **Write**: everything that goes to Room, DataStore, an export file or a CSV is passed through `PlaceStorage.strip`.
  A Google place becomes a *stub*: its place id with an empty name and `PlaceStorage.UNKNOWN` coordinates
  (`isStub`). My places and favorites keep the user's own label and list names, a dropped pin (no place id) keeps its
  coordinates, typed search text stays. A tab is stored without its results snapshot, and a search anchor that is a Google
  place is dropped.
* **Read**: stubs are filled in again in memory with `PlaceStorage.hydrate`, using a `PlaceHydrator`. The real one is
  `data/google/PlaceResolver` (Place Details with `PlacesFieldMasks.SUMMARY`, kept in a memory map for the app run; a
  failed id is not asked again for a while, so an offline start does not repeat requests). `PlaceHydrator.NONE` is for tests.
* `TabRepository`, the `*.toEntity()` mappers in `data/local/Entities.kt`, `UserDataRepository` and the 快走 record
  repository (`data/local/BriskRecords.kt`, route ends as `gp:<place id>` keys, `PlaceStorage.PLACE_KEY_PREFIX`) are the
  callers. A new table or file that holds a place must use the same two functions.
* Route results (Google or Valhalla) and 「ルート沿いで探す」 results are memory only (`TabRouteState`,
  `AlongRouteState`). Route history stores the `RouteRequest` (stripped), not any result.
* Without the user's Google key there are no searches and no routes: the map shows one card that leads to the setup
  (`NoKeyCard`), and `RouteError.GoogleKeyMissing` is the route-side error.

## Local storage

Room database `YurusakaDatabase`, **version 1** (`YurusakaDatabase.VERSION`, file `yurusaka.db`). Entities and tables:

| Table | Entity | Notes |
|---|---|---|
| `request_log` | `RequestLogEntity` | outgoing request log, index on `timestampMs`, newest 500 |
| `tabs` | `TabEntity` | tab state as JSON (`TabJson`), stripped by `PlaceStorage` |
| `labeled_places` | `LabeledPlaceEntity` | my places: 自宅, 職場, custom labels, pinned chips |
| `favorites` | `FavoriteEntity` | favorites |
| `place_lists` | `PlaceListEntity` | user lists (create / rename / delete, CSV export) |
| `search_history` | `SearchHistoryEntity` | search history |
| `route_history` | `RouteHistoryEntity` | saved `RouteRequest`s and bookmarks (at most `KEEP_UNBOOKMARKED` = 50 unbookmarked) |
| `brisk_records` | `BriskRecordEntity` | finished 快走 sessions (numbers and route-end keys only) |

All of it stays on the device. Backup is the one-file JSON export / import (設定 → バックアップ, `UserDataTransfer`,
`core/export/UserDataExport`); importing merges with last-write-wins (`core/sync/SyncEngine`), so it never overwrites newer rows.

Schema changes:

* `YurusakaDatabase.MIGRATIONS` lists every migration (empty at version 1). A new version adds its migration there.
* No `fallbackToDestructiveMigration`. Never add one: it would wipe the user's places.
* KSP exports schemas to `app/schemas` (`room.schemaLocation`). The JSON for a new version must be committed together
  with its migration.
* Checklist: bump `VERSION`, add the migration to `MIGRATIONS`, generate and commit `app/schemas/.../<VERSION>.json`,
  check `PlaceStorage` covers any new place column, and check the export / import codecs (`core/sync/SyncCodecs`).

DataStore (`SettingsRepository`, `RouteSettingsRepository`) holds: the `setup_done` flag, map traffic on/off, the hill
settings (坂の避け方, 迂回してよい時間, 長い坂とみなす時間), the 快走 settings, the transit-suggest threshold
(`TransitSuggest`), the last 「ルート沿いで探す」 keywords, and the key overrides (encrypted).

## Secrets and keys

* `SecretCipher`: AES-256-GCM. The key lives in the Android Keystore (`KeystoreKey`); the ciphertext is stored in
  DataStore. Used for the key overrides only.
* `ApiKeys` / `ApiKeyProvider`: two user values, the Google key (`googleMaps`, Places and Routes) and the optional
  Valhalla URL. `BuildConfig` values from `local.properties` are the defaults for developer builds; values entered in
  `SetupScreen` or 設定 overlay them. Official release builds leave both blank.
* The **Maps SDK key** is a different key: it is in the manifest (`MAPS_SDK_API_KEY`), restricted to "Maps SDK for
  Android" and the app's package and signing SHA-1, and it only draws the map (free). The user's key is never put in
  the manifest, and the Maps SDK key is never used for REST calls. Never print or commit either.
* `SetupScreen` shows the package name and the signing SHA-1 (`platform/AppSignature`) so the user can restrict their own key.

## Language enforcement

Language is enforced in one place each:

* `core/i18n/AppLanguage`: the API language (`languageCode=ja`, `regionCode=JP`).
* `LocaleEnforcer` and `res/xml/locales_config.xml`: app locale `ja` only.
* `res/values/strings.xml` is the only strings file. `app/src/test/.../ResourcesPolicyTest.kt` enforces this. Library
  names and licence texts in `LicensesScreen` are shown as published (English) and are generated, not in `strings.xml`.

## Credits

* 「標高: 国土地理院（標高タイルを加工）」 must be shown wherever slopes are shown (the 徒歩 card).
* 「© OpenStreetMap contributors」 must be shown wherever an OpenStreetMap (Valhalla) route is shown.
* Google attribution comes from the map itself.
* Third-party library notices are generated at build time by the AboutLibraries plugin
  (`res/raw/aboutlibraries.json`) and shown in 設定 → オープンソースライセンス (`LicensesScreen`). New runtime
  dependencies must be permissive (Apache / MIT / BSD), see `CONTRIBUTING.md` and `NOTICE.md`.

## Transit is a handoff, not a feature

The app has no transit routing. When the walk is longer than a setting (`TransitSuggest.DEFAULT_MIN` = 20 minutes,
5 to 90 in 設定), or there is no walking route, the route sheet shows the 「電車・バスで行く」 card
(`TransitCard`): it opens Google Maps (transit mode) and, when both ends have a name, Yahoo!乗換案内 with the same start,
goal and time (`MapsHandoffs`, `YahooHandoffs`). Do not add a transit API or transit result models.

## Updates

`UpdateManager` reads the latest GitHub Release of this repository (anonymously, the repository is public), compares the
version names (`core/update/VersionName`), downloads the APK and installs it through `ApkInstaller` (設定 →
アプリの更新). A build with another signature cannot be installed over the official one.

Test channel: pushes to `develop` publish pre-releases `v<x.y.z>-dev.N` (`preview.yml`, built with
`-PversionSuffix=-dev.N`, so `BuildConfig.VERSION_NAME` is `x.y.z-dev.N` while `versionCode` is that of `x.y.z`).
With the setting `receivePreviews` (設定 → アプリの更新 → 「テスト版を受け取る」, off by default)
`GithubReleaseApi` lists the 30 newest releases and picks the highest by `core/update/VersionOrder` (`-dev.N` is below
the same `x.y.z`); off, it uses `releases/latest` (stable only). `UpdateManager` offers a release only if
`VersionOrder.isNewer` it than the installed name, so the check works for equal version codes. Installed
`0.3.0-dev.7` with previews off and stable `0.2.1` published: nothing is offered (turn previews on, or install by hand).

## Tests

* `./gradlew testDebugUnitTest`: unit tests plus Robolectric and Compose UI tests (`app/src/test`, `app/src/androidTest`).
  The Google map is replaced by a placeholder in tests (`LocalMapEnabled`).
* `./gradlew -p tools/jvm-check test`: pure-logic tests without the Android SDK.
* Real-device behaviour (map, permissions, Keystore, GPS in follow mode, vibration, the installer, the 快走 foreground
  service with the screen off) cannot be covered by these tests; check it by hand on a device.

## Long-running work

Only one thing runs beyond the screen: a 快走 (`BRISK_WALK.md`, "Pocket mode"). Its state lives in the app-scoped
`service/BriskRunner` (not in a ViewModel); `RouteViewModel` delegates to it and the UI observes its flows. A foreground
service of type `location` (`BriskWalkService`) only keeps the process in the foreground while the runner has a walk; it
holds no logic. Follow mode without a 快走 stays in `RouteViewModel` and has no service. Memory only: process death ends
the walk without a record. No `ACCESS_BACKGROUND_LOCATION`: the service is started from a tap, with the app in front.
