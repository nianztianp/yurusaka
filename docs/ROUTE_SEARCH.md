# ルート沿いで探す (search along the walking route) — design

Scope: search places along a Google walking route (in the route preview and in follow mode) and add one as a walking
stop (「経由する」). Phases 1a (preview search), 1b (経由する) and 1c (follow mode) are implemented; see section 8. Rules kept:
Google Places and Routes content is memory only (see `ARCHITECTURE.md`), Routes = walking only, no transit routing, pins
(`placeId == null`) work by coordinates, all UI strings Japanese in `strings.xml`.

The UI description of the finished screens is in `UI.md` ("ルート沿いで探す"); this file is the design and the API facts behind it.

## 1. Decisions in one table

| Topic | Decision | Why |
|---|---|---|
| Walking search | Places Text Search with `searchAlongRouteParameters` + `routingParameters` (WALK) + `routingSummaries`, **one request per keyword** | Google does the corridor search and gives per-place walking legs; detour = legs − direct |
| Detour levels | One fetch per keyword; levels are **local filters** (寄り道なし ≤ 2, 少し ≤ 5, しっかり ≤ 12 min) | 「少し寄り道で探す？」 costs 0 requests and is still opt-in (just a filter switch) |
| Pick a place | `computeRoutes` with `intermediates` (stops, not via points) → new walking route, same follow mode | Legs split at each stop; the mapper concatenates all legs' steps |
| Entry point | Button on the walking route card and on the follow banner | 2 taps to results with remembered keywords |

## 2. API research (official docs, checked 2026-10)

### 2.1 Places API (New) Text Search along route
* `POST https://places.googleapis.com/v1/places:searchText`. Same endpoint the app already uses (`PlacesApi.searchText`).
* `searchAlongRouteParameters.polyline.encodedPolyline` takes **only an encoded polyline** (precision 5, the same format
  `PolylineCodec` encodes and decodes). The docs state **no maximum length or point count**. The app simplifies the route to
  ≤ 150 points (`PolylineSimplifier`, Douglas-Peucker, 10 m tolerance; `PlacesApi.MAX_ALONG_POINTS`, `ALONG_TOLERANCE_M`)
  so the body stays small; see risk R1.
* `routingParameters`: `origin` (LatLng; required to get durations; **overrides the polyline's start**, which is how follow
  mode starts from the live position), `travelMode` = `WALK` (DRIVE / BICYCLE / WALK / TWO_WHEELER; **TRANSIT unsupported**).
* `routingSummaries` is a top-level array, same length and order as `places` (an empty entry if unavailable). Each has
  `legs[]` with `duration` ("597s") and `distanceMeters`. With a polyline the two legs are origin → place and place →
  polyline end. Requires the field mask `routingSummaries` AND an origin or polyline, else error. `directionsUri` is Preview:
  not requested.
* Paging: `pageSize` 1–20 (the app asks for 20 and does not page), max 60 results total. `locationBias` and
  `locationRestriction` are mutually exclusive; neither is sent with along-route (the corridor is the filter).
* **SKU**: a request is billed at the highest tier of any requested field. `routingSummaries` = **Text Search Enterprise +
  Atmosphere**: 1,000 free per month, then about US$40 per 1,000 (about 6 yen per request) as researched in 2026-10;
  check the current price list. Because the SKU is already the top tier, `places.rating`, `places.userRatingCount`,
  `places.currentOpeningHours.openNow` and `places.businessStatus` add no cost. The user's own key pays for this.

### 2.2 Routes API walking with `intermediates`
* `computeRoutes`: `intermediates[]` (Waypoint; `via=false` = a stop that creates a new leg): **up to 25**, no WALK-specific
  limit documented. No alternative routes with intermediates (`RoutesApi` sets `computeAlternativeRoutes` only when there
  are none). `optimizeWaypointOrder` is not used: stops are ordered by position along the route (section 5).
* Billing: the pricing page lists Compute Routes Essentials (10,000 free) / Pro (5,000) / Enterprise (1,000); it does not
  say whether intermediates change the SKU (R3). Expect Essentials or Pro: free at personal volume.
* Client: `RoutesApi.walkVia` / `walkThrough` build the request (`ComputeRoutesRequest.intermediates`, `null` when there are
  none so a plain request is unchanged). `RoutesFieldMasks.WALK` already asks for `routes.polyline.encodedPolyline`; the
  polyline is decoded by `WalkRouteMapper` into `Leg.Walk.polyline`, so **the encoded route polyline is already available**
  as the search input. `WalkRouteMapper` also fills `Leg.Walk.stops` (`WalkStop`).
* Keys: no new key; `GoogleApiHeadersInterceptor` already covers the Places and Routes hosts. Field masks live in
  `PlacesFieldMasks` and `RoutesFieldMasks`.

## 3. User flow, screen by screen

### 3.1 Walking route preview
1. The route sheet's Google walking card (`RouteSheet`) has 道案内を開始. Next to it is an outlined button
   **「ルート沿いで探す」** (Icons.Outlined.AddLocationAlt).
2. Tap opens **`AlongRoutePanel`**, an inline panel (like `NearbyPanel`, not a dialog; keyboard-first Back applies):
   * keyword chips (multi-select `FilterChip`): コンビニ, スーパー, ドラッグストア, カフェ, トイレ (`KeywordSet.DEFAULT_CHIPS`), then
     a text field 「ほかのキーワード」 with 追加 (comma, 、 or space separated). Max 4 keywords per search
     (`KeywordSet.MAX_KEYWORDS`). The keywords of the last search are preselected (`alongLastKeywords`).
   * level chips (single select): **寄り道なし (+2分まで)** [default], 少し (+5分), しっかり (+12分). The level is not
     remembered: it resets to 寄り道なし every time the panel opens.
   * a link to pick a stop by name or address (「経由地を指定（自宅・住所など）」, endpoint picker in `VIA` mode, see `UI.md`).
   * primary button **「探す」** (enabled when ≥ 1 keyword). Open + 探す = 2 taps when the remembered keywords are right.
3. Search runs; the panel shows a spinner row. On results the **panel folds into a one-line bar** 「ルート沿い: コンビニ・スーパー ·
   寄り道なし」 (`AlongBar`; tap re-opens with the same state), and the **route sheet collapses** (`routeSheetCollapsed`) so the
   map and tiles show. Unlike a normal search, the route view is **not** closed because the route is the point.
4. Results sheet (`AlongResultsSheet`), sorted by detour minutes then distance along the route: tile = number and name, badge
   **「+1分」** (green ≤ 2, amber ≤ 5, red ≤ 12; 「約+N分」 when estimated), the keyword tags, 「営業中 / 営業時間外」, rating, and
   「ルート上から徒歩N分」 (straight-line offset from the route at the app's walking pace), and a 「経由する」 button. Map:
   numbered markers coloured per keyword (`AlongMarkers`); the route polyline stays. A tile or marker tap opens the existing
   `PlaceSheet`.
5. Nothing at the chosen level: card text 「寄り道なしでは見つかりませんでした」 and, when a wider level has hits, a button
   **「少し寄り道で探す？」** (「3件あります」). Tapping it only switches the filter (0 requests), never automatic. At 少し with
   none: the same offer for しっかり. At しっかり with none: 「ルート沿いに見つかりませんでした」 plus 「ほかのキーワードで探す」, which
   re-opens the panel.
6. **経由する**: `RouteController.addStop` → one Routes call with `intermediates` = the stops sorted along the route → the tab's
   walk route is replaced; polyline and markers update; the card shows a stop row 「経由: セブン-イレブン ✕」. ✕ removes that stop
   and re-routes (1 Routes call; with no stops the original route comes back without a request). The results stay (keyed by the
   route's `searchedAtMs`, which a re-route keeps) and tiles of stops show 経由中.
7. Back: closes the panel, then the results, then the route sheet and route (the full chain is in `UI.md`). Stops are removed
   only by ✕ (or when the route is cleared), never by Back.

### 3.2 During follow mode
* `FollowBanner` has a small AddLocationAlt `IconButton` (「ルート沿いで探す」) left of 終了, shown once there is a fix: one tap
  from navigation. The panel is the same one, under the banner, at most 40% of the screen height so the banner stays visible.
* Search uses the **remaining route**: `RouteSlicer.remaining(points, snapped, segment)` and `routingParameters.origin` = the
  live fix, so detours are measured from where the user stands. Results appear as a tile strip at the bottom
  (`AlongResultStrip`, not a sheet; the camera is never moved). Each tile has 「経由する」 directly (1 tap). Result age: after
  3 minutes or 150 m of progress (`AlongStaleness`) a 「再検索」 chip replaces the badges (stale detours are misleading).
* 経由する re-routes **from the current fix**: origin = live position, stops = the chosen place plus the remaining earlier
  stops ahead (`StopOrdering.withStop`), then `restartFollow(newRoute)` (a new `FollowProgress`, position and bearing kept).
  Stops already passed are dropped quietly.
* Reaching a stop (within 30 m, `FollowProgress.STOP_REACHED_M`): the banner shows 「{店名}に着きました」 for a few seconds and the
  off-route warning is suppressed within 60 m of the stop (`STOP_QUIET_M`, indoor GPS drift). It is not "arrived" (that stays
  the final goal only, and needs no pending stop still ahead on the line).
* Without a fix there is no button; the preview search still works.

### 3.3 Back chain
Insert at the top of the existing order: 1 keyboard; **along-route panel (close); along-route results (clear markers, keep route
and stops)**; follow mode; picker; ... unchanged. See `UI.md` for the whole list.

### 3.4 Failures
* Offline / timeout (`IOException`): the panel keeps its selection and shows the network error text with 「もう一度探す」.
* 403 / quota (`GoogleApiException`): the existing search error text (`SearchError.Api`), plus the request log shows it. 429: same.
* Missing Google key: the same `SearchError.KeyMissing` text as any search (the entry point itself needs a route, which needs
  the key).
* Zero places at all (corridor empty): 「ルート沿いに見つかりませんでした」.
* No `routingSummaries` entry (or not exactly two legs) for a place: fall back to `DetourEstimate` (geometric, section 5),
  badge shown as 「約+3分」; places more than 600 m from the line are dropped.
* Route polyline missing (`WalkRouteMapper` fallback `[from, to]`): works (2-point line), detours less precise.
* Re-route fails: keep the old route, show 「経由地を追加できませんでした」 (card, results sheet or strip); the stop is not added.

## 4. API calls: exact shapes and cost

Along-route (per keyword; `languageCode=ja`, `regionCode=JP` come from the DTO defaults, `AppLanguage`):
```json
POST /v1/places:searchText   X-Goog-FieldMask: PlacesFieldMasks.ALONG_ROUTE =
  places.id,places.displayName,places.formattedAddress,places.location,places.types,places.primaryType,
  places.primaryTypeDisplayName,places.rating,places.userRatingCount,
  places.currentOpeningHours.openNow,places.businessStatus,routingSummaries
{ "textQuery": "コンビニ", "languageCode": "ja", "regionCode": "JP", "pageSize": 20,
  "searchAlongRouteParameters": { "polyline": { "encodedPolyline": "<simplified, remaining route>" } },
  "routingParameters": { "origin": { "latitude": 35.0, "longitude": 139.0 }, "travelMode": "WALK" } }
```
Places that are `CLOSED_PERMANENTLY` or have no location are dropped. If Google answers 400 (the polyline limit is
undocumented) the points are halved and the request is made once more (`PlacesApi.searchAlongRoute`).

Direct duration: preview = the route's own duration in seconds (`Route.durationSec`, else `durationMin * 60`); follow = remaining
metres at the route's own pace. Detour seconds = `legs[0].duration + legs[1].duration − directSec` (min 0, `DetourMath.detourSec`).
Durations are parsed with `WalkRouteMapper.parseSeconds`.

Re-route: `ComputeRoutesRequest` gets `intermediates: List<RoutesWaypoint>? = null`; the field mask is unchanged (legs and steps are
already included).

| Action | Requests | Tier | Free per month | After free |
|---|---|---|---|---|
| 探す, K keywords | K Text Search | Enterprise + Atmosphere | 1,000 | about 6 yen each |
| 経由する / ✕ | 1 Routes walking | Essentials / Pro (R3) | 5,000–10,000 | about 1.5 yen |

Typical use: 2 keywords + 1 stop = 3 calls. 100 uses a month = 200 Enterprise requests, inside the free cap. Level changes,
sorting and tile taps are local (0 requests). Cache: per tab, per (keyword, route key and duration) in memory
(`AlongRouteController`'s `KeywordCache`), so re-adding a keyword or re-opening the panel does not re-request; cleared when the
route changes or the tab's route is cleared. Follow-mode searches are never cached. Google Places content is held in memory
only (no Room), which also matches the data-handling terms.

## 5. Pure logic (`core/route/along/`, no Android imports, tested by `tools/jvm-check`)

* `DetourLevel` enum NONE(2), SLIGHT(5), FULL(12) with `limitMin` and `next()`; the labels are strings in `strings.xml`.
* `DetourMath`: `detourSec(legsSec, directSec)` (≥ 0); `minutes(sec)` = ceil(sec / 60); `levelOf(sec)` (null if > 12 min).
  Boundaries: 120 s → NONE, 121 s → 3 min → SLIGHT.
* `DetourEstimate.roundTripSec(offsetM)` = round trip 2 × offset at 80 m/min (`Walking.METERS_PER_MINUTE`), using
  `RouteGeometry.snap`; `withinReach(offsetM)` drops places > 600 m from the line.
* `AlongHit(place, legSec)` (what the client returns) → `AlongCandidates.build(keyword, hits, route, directSec)` →
  `AlongCandidate(place, keywords, detourSec, toPlaceSec, alongM, offsetM, estimated)`.
* `AlongRanking.rank(candidates, level)`: dedupe by `place.id` (`merge`: keywords joined, lowest detour kept), keep
  minutes ≤ the level's limit, sort by detour seconds, then `alongM`, then rating descending (none last), then name.
  `AlongRanking.offer(candidates, level)`: the next wider level that has hits, and how many, when the current level is empty
  (drives 「少し寄り道で探す？」); never offered from the widest level.
* `PolylineSimplifier.simplify(points, toleranceM, maxPoints)` (Douglas-Peucker, keeps endpoints; raises the tolerance if still
  too many). `RouteSlicer.remaining(points, snapped, segment)`: the snapped point + the rest.
* `StopOrdering.byAlong(stops, geometry)` (stable) and `StopOrdering.withStop(pending, chosen)` (follow mode, no duplicates within 5 m).
  Stops passed in follow mode are dropped by `FollowProgress`.
* `KeywordSet.normalize(raw)`: trim, collapse whitespace, split on `,`, `、` and spaces, distinct, ≤ 4; `DEFAULT_CHIPS`;
  `encode` / `decode` for DataStore.
* `AlongStaleness.isStale(origin, here, searchedAtMs, nowMs)`: moved ≥ 150 m or ≥ 3 minutes old.

Tests (`app/src/test/.../core/route/along/` and `data/google/`):
1. `DetourMathTest`: 300 + 240 − 480 = 60 → 1 min; negative → 0; boundaries 120 s NONE, 121 s SLIGHT, 300 s SLIGHT, 301 s FULL,
   720 s FULL, 721 s null; an 80 m offset → 2 min round trip (NONE), 81 m → 3.
2. `AlongRankingTest`: one place from two keywords → one item with both tags and the lowest detour; tie → smaller `alongM`; no rating
   last; `rank` never returns items above the level; `offer`: NONE empty but SLIGHT has 3 → (SLIGHT, 3); FULL empty → null.
3. `AlongCandidatesTest`: two legs → exact detour; other layouts → estimate (`estimated = true`); out of reach → dropped.
4. `PolylineSimplifierTest`: keeps first and last, ≤ `maxPoints`, deviation ≤ tolerance, a 2-point input unchanged.
5. `RouteSlicerTest`: start, middle, end (never empty).
6. `StopOrderingTest`: a shuffled list is ordered along the route; `withStop` keeps earlier stops and drops duplicates.
7. `KeywordSetTest`: duplicates collapse, more than 4 is cut to 4.
8. `AlongStalenessTest`: 150 m and 3 minute boundaries.
9. `PlacesApiAlongRouteTest` (MockWebServer): the body contains `searchAlongRouteParameters` and `routingParameters.travelMode=WALK`,
   the field-mask header contains `routingSummaries`, a missing summary entry gives no legs, a 400 retries with fewer points.
   `RoutesApiViaTest`: `intermediates[0].location.latLng` is serialized.
10. `ResourcesPolicyTest` keeps passing (all new strings in `strings.xml`).

## 6. Data and state model

* `core/model/Route.kt`: `Leg.Walk.stops: List<WalkStop>` (`WalkStop(name, coord, alongM)`, display and follow's "reached" check).
* `ui/route/RouteState.kt`: `TabRouteState.viaStops: List<ViaStop>` (id, name, coordinate), in memory only like the rest of the
  route state. `ui/route/AlongRouteController`: `states: StateFlow<Map<tabId, AlongRouteState>>` with `AlongRouteState(routeKey,
  keywords, level, status, candidates, error, searchedAtMs, origin)`; `origin` is non-null only for follow-mode searches.
* Persistence: `RouteRequest` and route history are **unchanged** (no stops, no results); tab restore therefore loses stops
  (acceptable; open question Q1). DataStore: only `along_last_keywords` (`RouteSettingsRepository.alongLastKeywords`). No Room
  change.
* Visible-tab rule: `AlongRouteController.retain` cancels other tabs' running searches and drops results that do not belong to the
  shown walking route.

## 7. Where it lives

* Pure logic: `core/route/along/*` (section 5).
* Data: `data/google/AlongRouteDtos.kt` (request and summary DTOs), `PlacesApi.searchAlongRoute`, `PlacesRepository.alongRoute`,
  `PlacesFieldMasks.ALONG_ROUTE`, `RoutesApi.walkVia` / `walkThrough` / `buildWalkRequest`, `WalkRouteMapper` (fills `Leg.Walk.stops`).
* UI: `ui/route/along/{AlongRoutePanel,AlongResultsSheet,AlongResultStrip,AlongMarkers}.kt`, `ui/route/AlongRouteController.kt`,
  `RouteController` (re-route, `walkFrom`), `RouteViewModel` (`alongSearch*`, `followVia`, `restartFollow`), `RouteSheet` (button,
  stop rows), `FollowBanner` (button, stop line, reached text), `FollowProgress` (stop-reached and quiet zone), `MapScreen` (slots,
  Back chain, marker layer).
* Strings: `along_*` and `follow_*` in `res/values/strings.xml`.

## 8. Status

**Phase 1a (walking preview)**, **1b (経由する, ✕, `Leg.Walk.stops`)** and **1c (follow mode: banner button, remaining-route slice,
strip, `restartFollow`, stop-reached logic, staleness chip)** are implemented.

Not built (ideas): an exact remaining direct time for follow (one Routes call instead of metres at the route's pace); user-pinned
keyword chips (a long-press editor); a monthly Enterprise request counter with a warning near the free cap.

Each change: branch + PR, `./gradlew testDebugUnitTest assembleDebug` and `./gradlew -p tools/jvm-check test`.

## 9. Risks and open questions

* R1 Polyline limit undocumented: the route is simplified to 150 points; on a 400 the points are halved and the request is made
  once more. If it still fails, the error is shown.
* R2 The `routingSummaries` leg layout for along-route (2 legs) is inferred from the docs and has not been checked against a real
  response in this repository. Anything but two usable legs falls back to the geometric estimate (flagged 約).
* R3 Routes SKU with `intermediates` is unclear; check in Cloud Console billing after the first weeks.
* R4 Along-route returns ≤ 20 places per keyword: dense areas may hide a +1 minute shop behind +4 ones. Mitigation: the sort is by
  our own detour, and 20 per keyword × up to 4 keywords is ample for a walking corridor.
* R5 Google's own ordering is relevance, not detour; the 12-minute cap can drop good matches. Accepted.
* R6 Opening hours: `openNow` is "now", not "when I arrive"; shown as a hint only.
* Q1 Keep stops across tab restore (add `stops` to `RouteRequest`, JSON-compatible via default)? Default no.
* Q2 Does 寄り道なし count 2:00 exactly or "about 2"? Decided: ceil, so 2:01 is 少し.
* Q3 A cap on re-routes per walk in follow mode (each is a Routes call)? None; it is free tier at personal volume.
