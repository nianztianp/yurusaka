# Hills on walking routes

Google Maps neither avoids uphill walks nor shows where the slopes are. ゆる坂マップ does both: when a walking route
goes uphill it looks for a better one automatically, and it shows the uphill parts in orange and red.

This is the design log of the feature (versions refer to the app it was first built in).

## What was built

* **Heights**: 国土地理院 標高タイル (`data/elevation/GsiElevation.kt`): free, no key, the 5 m laser mesh (DEM5A) first,
  then DEM5B, then the nationwide 10 m mesh (DEM10B). Tiles are static, so the PNGs are cached in `cacheDir/gsi-dem`
  (≤ 40 MB, a 404 is remembered) and decoded tiles in memory. Credit 「標高: 国土地理院（標高タイルを加工）」 is shown in the 徒歩 card
  (GSI content terms, PDL1.0: 出典 and 加工の明示).
* **Profile** (`core/route/walk/Slope.kt`): the line is sampled every 10 m, heights smoothed (±20 m), grades over 30 m.
  Uphill only (direction of travel): 上り ≥ 4 % (orange), 急な上り ≥ 8 % (red), stretches ≥ 20 m, gaps < 15 m merged.
  `ascentM` = total climb.
* **Choice** (`WalkChoice.kt`): effort = minutes + climb / 4 m (4 m of climb ≈ one more minute; since issue #4 the Tobler
  effort below, this rule is the fallback). The route with the least
  effort is shown first if it is at most +8 min and +35 % (always +1 min allowed) and saves ≥ 1 min of effort; otherwise
  Google's default stays. Without heights (offline) Google's order stays and nothing is coloured.
* **Finding better routes** (`WalkPlanner.kt`): every walking request now asks Google for alternatives
  (`computeAlternativeRoutes`, up to 3 more, same Essentials SKU). If the best of them still climbs ≥ 8 m and the trip is
  ≤ 4 km straight-line, 4 detours are requested around the biggest hill: via points (`via: true`) 250 m and 500 m to
  either side of its middle. Detours that are the same way as a known route (all points within 30 m), or more than 8 min
  slower than the fastest, are dropped. 5 s time limit; any failure just leaves the detours out.
* **UI**: the 徒歩 row says 「上り 12 m」 / 「ほぼ平坦」 and 「坂の少ないルート」 when the shown walk is not Google's fastest.
  Selected: chips 「最短 · 12分 · 上り 20 m」「坂が少ない · 14分 · ほぼ平坦」 to switch, 最大勾配 and a legend. On the map
  the uphill stretches are drawn solid orange/red over the blue dots; the other walks are grey dotted lines, tap one to
  show it. Follow mode: one small line 「▲ 120 m先から急な上り坂（200 m）」 / 「▲ 上り坂 あと 80 m」 within 150 m.

## 0.3.5 (user feedback on the device, 2026-10-23)

The first build showed six chips, all slower *and* hillier than the fastest walk, and the panels covered the route.
* Routes slower and hillier than another (climb within 2 m counts as equal) are no longer offered; at most 3.
* Google Maps-style layout: while a route is open the search box and place chips are hidden (the route panel takes
  their place); new results fold the route panel to one line 「出発 → 目的」 (tap to open); the results sheet's fold
  button sits on its drag handle; the 徒歩 card is shorter (one legend line, 道順 folded behind 「道順を見る」, route
  chips on one sideways-scrolling line); time bubbles 「13分 ↑4 m」 on the map where the routes part (tap = show it).
* The map's content padding follows the panel and the sheet, so a fitted route lands in the visible gap.
* Walking line about 1.7× wider (20 px dots, 27 px outline); the follow-mode location dot is half its size (18 dp).

## 0.3.8: 急坂なし / 坂なし (user request of 2026-10-25)

the user is fine with about 8 min more walking to avoid slopes ("no red slope", "no slope" routes, not only 坂が少ない).
* **Labels** (`WalkChoice`, pure): 急坂なし = no red span (orange allowed); 坂なし = no orange and no red span. Only the
  quickest route of each kind that is at most `AVOID_MAX_EXTRA_MIN = 12` min slower than the fastest carries the chip
  tag (坂なし wins when one route is both; the quickest route itself reads 「最短 · 急坂なし」). Chip text as before:
  「急坂なし · 26分 · 上り 12 m」. Those two routes are exempt from the dominance filter and from the cap
  (`MAX_OPTIONS` stays 3: first + at most two avoid routes always fit). Routes without heights never qualify.
* **Search** (`WalkPlanner`): round 1 as before, but around the biggest red span (orange as fallback) and also started
  when the shown route has a red span; detours up to +12 min are kept. Round 2 (no 急坂なし route yet, trip ≤ 4 km):
  the round-1 detour with the least red metres (then quickest) is taken and detoured around its biggest red span with
  two via points (its own and the new one, in order along the route; Routes API `intermediates` with `via: true`,
  `RoutesApi.walks(vias = ...)`). Up to 4 calls per round, one 8 s limit for both; what arrived before is kept. No third round
  for 坂なし: if none is found the chip is simply absent.
* **Setting** 設定 → 坂の避け方 (`WalkAvoid`, DataStore `walk_avoid`): おまかせ (default) / 急な坂（赤）を避ける /
  坂（橙・赤）を避ける. With 急坂 or 坂 chosen, the route shown first (also used for 道案内 and the map bubble) is the
  quickest route satisfying it within +12 min; none → the おまかせ pick and the card says 「急坂を避けるルートは見つかりませんでした」
  (「坂を避ける…」). With おまかせ the card stays silent.
* Cost: round 2 adds up to 4 Routes calls on trips ≤ 4 km whose shown walk still has a red span (so ≤ 8 detour calls total).
* Not verified on a device: whether Google returns sensible walks for two via points; the DEM-based red/orange spans decide everything.

## 0.3.9: red metres in the choice (user feedback on 0.3.8, 2026-10-25)

On a trip to a hilltop a station → a hilltop shop the card showed one route only: every way climbs about the same, so the gentler
zigzag was "dominated" by the quicker one. And 「坂が少ない」 still had red with no hint that no red-free route existed.
* **Dominance** (`WalkChoice.dominated`): a route is dropped only if another is no slower, climbs no more (±2 m), has no more
  red metres (`WalkCandidate.steepM`, ±10 m) and no higher steepest grade (`steepestPercent`, ±1). Same climb, less red: kept.
* **急坂が少ない** (`WalkChoice.leastSteep`, `WalkLabel.LESS_STEEP`): only when no 急坂なし route exists within +12 min: the route
  with the fewest red metres (tie: lower steepest %, then quicker) within +12 min, if it has ≥ 20 m less red or a ≥ 2 points
  lower steepest grade than the quickest route. Exempt from dominance and cap; priority 坂なし, 急坂なし, 急坂が少ない; still
  first + at most 2. With setting 急な坂を避ける and no red-free route this route is shown first (before the おまかせ pick).
* **Hidden routes**: `WalkPlanner.planWithHidden` returns `Plan(routes, hidden)` (`plan` still returns the routes).
  `TabRouteState.walkHidden`; the 徒歩 card shows a small grey 「ほかに 3 ルート（遅くて坂も同じ）」; a tap moves them into
  `walkOptions` as chips (memory only, no API call).
* **Note**: when the shown walk has red and no 急坂なし route exists: 「急坂なしのルートは見つかりませんでした（+12分以内）」
  (any setting; it replaces the old 急坂 setting note; the 坂 setting note remains for 坂なし).
* Limits: the chip tag logic in the card runs on the routes it has, so after expanding hidden routes labels are the same ones.

## 0.3.10: far 急坂なし routes (user request of 2026-10-25)

The card said 「急坂なしのルートは見つかりませんでした（+12分以内）」; the user wants the option to still see red-free routes that are +12 min or more.
* **Far list** (`WalkPlanner.Plan.far`, `TabRouteState.walkFar`, memory only like `walkHidden`): red-free routes more than
  +12 and at most `WalkChoice.FAR_MAX_EXTRA_MIN = 30` min slower than the fastest, quickest first. `addDetours` keeps detours up to
  +30 but, beyond +12, only red-free ones; those never enter the normal choice (`WalkChoice.order` sees only routes within the old limits
  plus Google's own), so chips, labels and the auto-pick are unchanged.
* **Round 3** (`WalkPlanner`): when after rounds 1-2 no red-free route is within +30, detours with via offsets 750 m and 1000 m to both sides of the
  biggest red stretch of the shown route (4 calls). Trips <= 4 km only; `DETOUR_TIMEOUT_MS` is now 10 s for all rounds together.
* **UI**: when no 急坂なし route is within +12 but a far one exists, a small tappable line replaces the note:
  「急坂なしなら +18分（34分）· 表示」 (「坂なしなら …」 when that route is also slope-free). Tap = `RouteController.showFarWalk`:
  the route is added as a chip 「急坂なし · 34分 · 上り 40 m」 and selected (map, 道案内). No API call. With the setting 急な坂 / 坂を避ける
  the +12 pick is still shown first (a far route is never auto-selected); the line appears the same way
  (`WalkChoice.farPick`; with 坂を避ける and no 坂なし route on the card, a far 坂なし route is offered first).
  With no far route either: 「急坂なしのルートは見つかりませんでした（+30分以内）」.
* Cost: up to 4 more Routes calls (round 3) only on trips <= 4 km where no red-free route within +30 was found.

## 0.4.0: Valhalla candidate, 「ここを経由」, purple downhill (user decision of 2026-10-25: both + purple downhill)

Google often has no gentle way up a hill (a station → the hilltop). Three additions:

### Valhalla (OpenStreetMap) as an extra candidate
* **Endpoint**: a Valhalla server the user sets in 設定 (empty = off), e.g. the public FOSSGIS server. Request (`data/valhalla/ValhallaApi`):
  `costing: "pedestrian"`, `costing_options.pedestrian.use_hills: 0.0` (`walkway_factor` left at its default), `directions_options: {language: "ja-JP", directions_type: "instructions"}` (0.4.2; the old top-level `language` works too). The server translates only part of a sentence (「右方向です。その先the crosswalkです。」, 「関内さくら通り/Kannai Sakura-dori Avenue」), so `ValhallaRouteMapper.japanese` swaps known English words, keeps the Japanese half of 「日本語/English」 and otherwise falls back to a manoeuvre phrase (右へ / 左へ / 直進 …),
  `directions_type: "instructions"`, two `locations`. Answer: `trip.legs[0].shape` (polyline **precision 6**, `PolylineCodec.decode(..., 6)`),
  `trip.summary` (`time` s, `length` km), `maneuvers[]` (`instruction`, `type`, `length`, `begin_shape_index`).
* **Terms** (fossgis.de Nutzungsbedingungen): at most 1 request per second (`RequestThrottle`, client-side, queues callers), a real
  User-Agent (`Yurusaka/<versionName> (+repository URL)`), 「© OpenStreetMap contributors」 where the route is displayed (card line
  `walk_osm_credit` while the shown walk is Valhalla's, the chip says 「OSM経路」, the follow banner repeats the credit), no heavy use (one call
  per walk search). **They may stop the service at any time**: it is strictly optional, every failure (network, HTTP error, bad body,
  4 s timeout `RouteController.VALHALLA_TIMEOUT_MS`) is silently "no extra route". There is no setting to turn it off (not asked for).
* **When**: `RouteController.walkRoutes`, one call in parallel with Google's walk request, only when the straight-line trip is <= 4 km
  (`WalkChoice.DETOUR_MAX_TRIP_M`, like the detours) and only for a route search (the preview), never for the re-routes of follow mode
  (`walkFrom`), 「経由する」 or 「ここを経由」. Goes through the shared OkHttp client, so 設定 -> 通信ログ shows it like the other APIs.
* **Mapping** (`ValhallaRouteMapper`): `Route(provider = VALHALLA_WALK)` with one `Leg.Walk` exactly like Google's (minutes = ceil(time / 60),
  `durationSec`, meters, polyline, `steps`). `Provider.isWalk` is true for both providers (handoffs, follow). Steps carry Valhalla's own
  Japanese text with the trailing 。 removed (「右方向です」, 「左方向です。その先坂道Aです」); `startAlongM` is measured on the decoded line
  (the way `FollowProgress` measures), `maneuver` maps the Valhalla type to the Google names the banner arrows know (`maneuverName`).
* **Planner** (`WalkPlanner.planWithHidden(..., extra)`): the route is one more candidate. It is profiled with the DEM, dropped when it
  is the same way as a known route (`sameWay`, 30 m) or more than +30 min slower, and beyond +12 min kept only when red-free (so it feeds
  the far list, never the normal choice). Google's default stays index 0. It takes part in 急坂なし / 坂なし / 急坂が少ない / dominance
  like any route, and when it is the route to show first the Google detour rounds look at it (and are skipped when it is already flat).
  Chip text gets 「OSM経路」, e.g. 「急坂なし · 26分 · 上り 12 m · OSM経路」.
* **Follow mode**: works (`beginFollow` accepts both providers). What degrades: the turn text is Valhalla's literal 「右方向です」 style
  (no street names unless it names the road), the destination step reads 「目的地に到着しました」, and the walking time is Valhalla's
  pedestrian speed, not Google's (the two can differ by a minute or two). Re-routing from the live position (経由する in follow mode)
  asks Google, so the followed route can switch to a Google route then. 道順を見る lists the same steps.
* **Checked 2026-10-25** (one request from the cloud container, status 200): a station (35.4425, 139.6237) -> the hilltop (35.4495, 139.6175).
  Valhalla (`use_hills: 0`): 1464 m, 19 min, 133 points, via 坂道A / 通りB. Google's default: 1152 m, 19.5 min; its two alternatives
  1320 m and 1303 m. With the same DEM sampling (a script, not the app): Valhalla climb about 41 m / 180 m of 8 %+ / steepest 10 %,
  Google default 56 m / 360 m / 21 %, Google alternatives 41 m / 130 m / 18 % and 47 m / 280 m / 19 %. So `use_hills: 0` gives a different way
  (up to 450 m away from Google's default) that is clearly gentler than Google's default and about as gentle as its best alternative.
  The recorded answer (verbal fields removed) is the test fixture `app/src/test/resources/valhalla/pedestrian_hill.json`.
* **Limits**: OSM paths and stairs are not flagged (Valhalla may use steps, `use_hills` only changes the cost); the 1 request/s and
  no-heavy-use terms are kept by design but a flood of searches would still be many requests; the service is a volunteer server.

### 「ここを経由」 (long-press pin card)
* While a walking route is open (the 徒歩 row chosen, route loaded), a long press shows the pin card in place of the route sheet
  (before, the card was hidden behind the sheet) with an extra button 「ここを経由」; ✕ on the card brings the sheet back.
* `RouteController.addManualVia`: the shown walk again through the point as a pass-through via (`RoutesApi.walkThrough`, `via = true`),
  profiled (`WalkPlanner.withSlope`), added as the chip 「経由 · 24分 · 上り 30 m」 (`TabRouteState.manualVia`, selected, violet marker on the
  map) and shown on the map/bubbles with the other walks. A second tap replaces the point. ✕ on the chip, a new search, or closing the
  route drops it. Memory only (`ManualVia`, never persisted).
* **With 「経由する」 stops**: the stops of the walk shown are kept; stops and the point are sorted along the chosen base walk
  (`ManualViaOrder.waypoints`, stops are `via = false` and the point `via = true` in one `intermediates` list). Adding or removing a stop
  while the manual chip is selected re-routes that chip (keeping its point) and leaves the other walks as they are. Picking another
  walk chip drops the stops as before but keeps the manual chip (it keeps the stops it was made with, `ManualVia.stops`).
* Limits: one manual point; a point that Google snaps to a far street gives a long loop (the chip shows the time); on failure the old
  chip stays and 「この地点を通るルートを作れませんでした」 shows.

### Steep downhill in purple
* `Slope.profile` also finds downhill stretches of grade <= -8 % over 30 m (>= 20 m, gaps < 15 m merged, same smoothing) as
  `SlopeLevel.STEEP_DOWN`, stored in the separate `SlopeProfile.downSpans` list (riseM is negative). **They are not in `spans`, `ascentM`,
  `steepestPercent`, `steepM`, `WalkCandidate`** or any choice / dominance / planner logic, so nothing about the picks changes.
* Drawn solid purple (`SteepDownhillColor`, #7B1FA2) over the dots; the legend gets 「紫 = 急な下り（8％〜）」 as a third part of the same small
  line (only when the walk has such a stretch). Follow banner: 「▼ 急な下り」 (purple) within 100 m of such a stretch, only when no uphill
  hint is shown.

## 0.4.3: 「この坂を迂回」 card (user request of 2026-11-21, item 18)

Tap a **red** (急坂) stretch of the shown walking line, in the route preview and in follow mode, or the red 「▲ 139 m先から急な上り坂（…）」
line of the follow banner (it means the red stretch being walked or next ahead, `HillDetour.nextRed`), to get a small card about that
one stretch. Orange and purple stretches are not tappable; a tap anywhere else reaches the map as before.
* **Tap target**: each red stretch also gets an invisible (transparent) 80 px wide polyline on top (`RoutePolylines(onSteepClick)`), because the
  drawn line is only about 22 px. Not tried on a device.
* **Card** (`ui/route/HillDetourCard.kt`, state `DetourUi` / `DetourPhase`, held in `RouteViewModel.detour`): header 「急な上り坂 · 240 m · 最大 14% · 登ると約4分」
  (peak grade = `SlopeSpan.peakPercent`, new in 0.4.3, the steepest 30 m grade on the stretch); while searching 「迂回ルートを探しています…」 with a
  small spinner; then 「迂回 +6分（上り 12 m）· おすすめ」 [迂回する] [このまま], or 「迂回すると +14分 · 登った方が早いです」 [それでも迂回] [このまま], or
  「この坂を避ける道は見つかりませんでした」 [閉じる]. × and Back close it. It sits in the bottom slot (instead of the route sheet / along strip) and closes by
  itself when the shown route, tab or follow changes. **Never applied automatically.**
* **Climb minutes** (`HillDetour.climbMinutes`): Tobler's hiking function `v = 6 e^(-3.5 |g + 0.05|)` km/h with the stretch's mean grade
  `g = rise / length` (at least 8 %): 14 % -> 51 m/min, 8 % -> 65 m/min. Slower than the route's own pace on purpose (it is what the hill costs).
  Rounded up, at least 1 minute.
* **Recommendation** (`HillDetour.recommend`): recommended iff `extraMin <= 迂回してよい時間` OR (`climbMin > 長い坂とみなす時間` AND `extraMin <= 2 * climbMin`).
  Defaults 10 and 5.
* **Settings** (設定 → 坂の避け方, −/+ steppers showing 「10分」): 「迂回してよい時間」 2–30 (default 10), 「長い坂とみなす時間」 1–15 (default 5), DataStore
  `hill_detour_limit_min` / `hill_long_climb_min`, clamped on read and write (`HillDetour.clampDetourLimit` / `clampLongClimb`,
  `RouteSettings.hillDetour`). Note under them: 「長い坂なら、登る時間の2倍まで迂回をすすめます」.
* **Search** (`RouteController.findDetour(DetourSpec)`): (1) preview without 経由 stops: the known walks (chips, hidden, far list, the manual chip) are
  checked first, no request; (2) otherwise via points 250 / 500 m to both sides of the tapped stretch (`WalkChoice.detourViasAround`, the same
  geometry as round 2) -> up to 4 `RoutesApi.walkThrough` calls in parallel (pass-through vias, the 経由 stops kept in order, `ManualViaOrder`), each
  profiled with the DEM (`WalkPlanner.withSlope`), logged in the request log like any Routes call. 6 s limit (`DETOUR_TIMEOUT_MS`), what arrived before is used;
  failure or nothing fitting -> 「見つかりませんでした」. Follow mode: from the live position through the stops still ahead to the destination (same
  inputs as 経由する / `followVia`, no tab state touched); the base time is the remaining time at the route's own pace.
* **Choice** (`HillDetour.choose`, pure): a candidate qualifies when it has heights, no red stretch on or within 40 m of the tapped stretch, it leaves the
  stretch (at least half of it more than 30 m from the candidate's line, so the same road with a different DEM reading does not count) and it is at most
  +30 min. Candidates that do not add red elsewhere (more than 20 m beyond the red the current route has outside this stretch) come first, then the quickest,
  then the flattest. `extraMin` = candidate minutes - current minutes (preview: whole walk; follow: rest of the walk).
* **迂回する**: preview (`RouteController.applyDetour`): a known walk is selected like its chip (added from hidden / far when needed); a new one becomes the
  selected 「経由」 chip (`ManualVia`, keeps the stops; it replaces an existing 「ここを経由」 point). Follow (`RouteViewModel.restartFollow`): follows the new
  route from here, the camera is not moved. Memory only; the only thing persisted is the two settings.
* Not verified on a device: the tap target, how Google routes through the via points on real hills, follow-mode re-routing.

## Tobler time model (issue #4)

The old effort `minutes + climb / 4 m` ignored descents and priced a short wall like a long ramp of the same height. Since
issue #4 one slope-dependent pace model drives the route choice, the follow-mode ETA and タイム挑戦.

* **Model** (`core/route/walk/SlopePace.kt`, pure): Tobler's hiking function `v = 6 e^(-3.5 |s + 0.05|)` km/h, `s` = rise / run,
  behind a `PaceModel` interface (`timeFactor(s)` = time per metre relative to the flat). Checked values (tests `SlopePaceTest`):
  −5 % → 6.00 km/h, 0 % → 5.04, +5 % → 4.23, +10 % → 3.55, −10 % → 5.04 (symmetric around −5 %), +20 % → 2.50. The often quoted
  "6 km/h at −2.86°" is degrees (tan 2.86° = 5 %); 5 km/h is reached at +0.2 % and −10.2 %, not at −2.86 % (that gives 5.57).
  Scaled to a flat pace with `Tobler.kmh(s, flatKmh)` (factor `flatKmh / 5.04`); the app has no pace setting, so the flat pace
  is implied by Google's (or Valhalla's) route time. Grades are clamped to ±45 %.
* **Samples**: `Slope.profile` now keeps the 10 m sample distances and the 30 m grade of each interval
  (`SlopeProfile.sampleAlongM` / `sampleGrades`, memory only like the rest of the profile). `SlopeTime` integrates over them.
* **Route choice** (`WalkChoice.effort`): `minutes × effortFactor`, where `effortFactor` (`SlopeTime.effortFactor`,
  `WalkCandidate.effortFactor`) is the length-weighted mean of `1 + 5 × max(0, f(s) − 1)` with `f` Tobler's time factor:
  time above the flat time counts `HILL_WEIGHT = 5` times, time saved gently downhill is not credited. Reasons: pure Tobler
  time prices 1 m of climb at only about 1/20 min, five times less than the old rule, and its downhill speed-up would make a
  route that climbs and drops back look as good as a flat one; this app is for people who avoid hills, so the weight keeps the
  old strength. Calibration at 80 m/min: 2 % → 4.4 m of climb per effort minute, 5 % → 4.2 m, 8 % → 4.0 m, 15 % → 3.5 m (the
  old rule: 4 m at any grade). Below −10 % Tobler is slower than the flat, so steep descents now cost (−15 % about a third of
  a climb of the same height, −20 % about as much as climbing at +10 %). All thresholds around it are unchanged (+8 min,
  +35 %, 1 min of gain, dominance, 急坂なし / 坂なし / 急坂が少ない, which go by minutes and spans and never by effort).
  **Fallback**: a candidate without samples (`effortFactor == null`: no heights, or a profile built without samples) uses
  `WalkChoice.legacyEffort`, the old rule with `CLIMB_M_PER_MIN = 4`.
* **Ranking changes** (golden fixtures `app/src/test/resources/golden/walk_routes.json`, test `GoldenWalkRoutesTest`, run by
  `tools/jvm-check` and the app's unit tests; each fixture pins the pick and the offered order under both models):

  | Fixture | Old pick | Tobler pick | Why |
  |---|---|---|---|
  | flat fastest vs +2 min with 6 m climb | fastest | fastest | effort 12 vs 15.4 (old 15.5) |
  | up and down 20 m at 5 % vs flat +3 min | flat | flat | 19.6 vs 18 (old 19.75); no downhill credit |
  | station → hilltop, 58 / 35 / 42 m climb | 35 m alternative | same | 36.1 / 29.8 / 33.4 (old 34.5 / 29.75 / 32.5) |
  | 6 m climb vs flat +1 min | Google's | Google's | gain under 1 min in both |
  | 30 m climb vs flat +10 min | Google's | Google's | the flat one is over +8 min |
  | **same minutes, same 25 m climb: 125 m wall at 20 % vs 625 m ramp at 4 %** | wall (a tie, Google's stays) | **ramp** | 17.5 vs 15.9: a steep metre of height costs more; the wall is then hidden as dominated |
  | **down 36 m: 200 m at −18 % vs −6 % street +1 min** | steep one (descents ignored) | **−6 % street** | 13.4 vs 11: steep descents cost |

  So the two changes are the ones the issue asked for. A climb at 2–8 % costs within about ±10 % of the old rule at 80 m/min,
  so routes that only differ by such climbs keep their pick except near a tie; ties (equal minutes and climb) can now flip
  towards the gentler route. The cost of a metre of climb now scales with the route's own pace (Google's minutes per metre):
  on a route Google walks at 70 m/min a metre of height costs about 14 % more minutes than at 80 m/min.
  The existing planner and choice tests (candidates without samples or with real profiles) are unchanged and pass.
* **Follow ETA** (`WalkEta.remainingSeconds(..., slope)`): the route's own time is spread along the line by Tobler's time factor:
  remaining time = route seconds × (Tobler-weighted metres ahead / Tobler-weighted metres of the whole line). The total stays the
  route's time (so the card and the banner agree at the start); a climb still ahead leaves more time than its metres, a climb
  behind less. Without samples: remaining metres at the route's pace, as before. The banner now also passes the exact
  `durationSec`, like the follow-mode detour and along-route search already did.
* **タイム挑戦**: continuous Tobler pacing instead of the SOFT class (`docs/BRISK_WALK.md`).
* **「この坂を迂回」 climb minutes** (`HillDetour.climbMinutes`) already used Tobler; it now calls `Tobler.kmh` (same numbers).
* **Not built**: Minetti 2002 metabolic cost (the Herzog 6th-degree fit, valid about −45..+45 %) could be a second `PaceModel`;
  its coefficients were only read on a secondary site, so it was left out. **Not verified**: Tobler is a population average from
  hiking data, not city pavements; `HILL_WEIGHT` and the ETA spread need checking on the device.

## 0.3.0: 歩き方 presets 車いす / ベビーカー / 高齢者 (issue #10)

Three more choices in 設定 → 坂の避け方 (`WalkAvoid.WHEELCHAIR / STROLLER / ELDERLY`, same DataStore key `walk_avoid`; an unknown
stored name still reads as おまかせ, the default is unchanged). The slope colours and legend (4 % / 8 %) are **not** changed (issue #11).
* **Limits** (`core/route/walk/SlopeLimits`, pure; KDoc cites the sources): the sources are the profile table of
  shiwaku/mlit-hokonavi (`api/profiles.py`, MIT; numbers and concept only, no code) and the grade ranks of the MLIT
  歩行空間ネットワークデータ整備仕様 (2024-07): A 0-5 %, B 5-8 %, C 8-18 %, Z > 18 % (read via a third-party PDF of one dataset; unverified
  against the spec itself).

  | preset | avoided above (up and down) | uphill cost | downhill cost |
  |---|---|---|---|
  | 車いす | 8 % | 5-8 % ×2.0, 8 %+ ×3.0 | 5 %+ ×1.5 |
  | ベビーカー | 18 % | 5-8 % ×1.2, 8-18 % ×1.5 | none |
  | 高齢者 (this app's own choice from the ranks) | 8 % | 5-8 % ×1.5, 8 %+ ×2.0 | 8 %+ ×1.5 |

  The ×1.2 (stroller 5-8 %), the ×3.0 (wheelchair 8 %+) and the whole 高齢者 row are not from the source table; tune after use.
* **「通れるが避ける」**: a limit never excludes a route. `WalkChoice.bestForLimits` looks at the routes at most +12 min
  (`AVOID_MAX_EXTRA_MIN`) slower than the fastest, using the 10 m samples of each profile (the same 30 m smoothed grades as the
  colours, up and down): the quickest by minutes + extra effort (`Σ length × (multiplier − 1) / 80 m per min`) among those with
  < 20 m beyond a limit (`PRESET_MIN_OVER_M`); when all have more, the one with the least beyond the limit, if that is ≥ 20 m less than
  the おまかせ pick has (else the おまかせ pick stays). Without heights the おまかせ pick stays. The route is shown first as with 急坂を避ける; the
  other chips, hidden routes, far routes and detour search work as before (the planner is unchanged: it still goes around the biggest
  red/orange hill, so a preset only chooses among Google / Valhalla candidates already found).
* **UI**: the three chips sit in the same row; below it a line says what the preset avoids and a red line says
  「段差・階段・歩道の幅は判定できません…通行できることを保証するものではありません」. In the 徒歩 card the same disclaimer shows while a preset is
  chosen, plus 「車いすの目安（勾配8%）を超える坂が約120 mあります」 when the shown walk has ≥ 20 m beyond the limit (the route is still shown).
  The legend and colours are the usual 4 % / 8 % ones, so a preset's 5 % or 18 % line is only in the text.
* **Not done**: the Valhalla `step_penalty` / `use_hills` per preset (issue #12); a 「ふつう / ゆるやか重視」 split of おまかせ; checking the
  limits against the MLIT spec text itself.
* Tests: `WalkPresetTest` (table, `load`, which candidate wins), `WalkAvoidSettingsStoreTest` (round trip).

## Cost

Per route search with a walk (≤ 8 km): 1 Routes call as before (now with alternatives) + up to 4 detour calls only when
the walk climbs ≥ 8 m and is ≤ 4 km. Personal use stays far under the free Essentials cap (10,000/month). GSI tiles: free.

## Limits and next options

* The DEM is the ground: footbridges, stairs inside stations and elevated walkways read as the ground below them.
  Stairs are not known at all (Google gives no stairs flag for walking).
* Detours only go around the biggest hill and only where parallel streets exist; the picks are only as good as Google's
  candidates, plus the optional Valhalla route since 0.4.0 (public FOSSGIS server, no key; see "0.4.0"). If it disappears the app
  silently goes back to Google only. Next option if the user wants a guaranteed service: Valhalla hosted by Stadia Maps (key needed,
  free tier non-commercial 200k credits/month) with the same mapper.
* Thresholds (4 %, 8 %, `HILL_WEIGHT` 5 with the 4 m per minute fallback, +8 min) are constants in `Slope` / `SlopeTime` /
  `WalkChoice`; tune after use on the device.
