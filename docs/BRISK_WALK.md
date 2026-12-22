# 快走 (brisk walking exercise), 0.4.5

as an exercise: follow mode and an exercise timer start together from one button, and the banner shows what to do now.

Code: `core/route/walk/BriskWalk.kt` (all pure logic, tests `BriskWalkTest`), `ui/route/BriskWalkUi.kt` (banner line, result card, mode
choice), `service/BriskRunner.kt` (the live walk: session, ticker, fixes, arrival, cues, saving; see "Pocket mode"), `service/BriskWalkService.kt`
+ `BriskNotifications.kt` (foreground service and notification), `ui/route/RouteViewModel.kt` (delegates, follow hooks), `platform/haptics/BriskVibrator.kt` (vibration + clock behind interfaces),
`core/route/walk/BriskVoice.kt` + `platform/voice/BriskSpeaker.kt` (voice cues, see "Voice cues"), settings in `RouteSettingsRepository` (DataStore keys `brisk_*`) and a 「快走」 section in 設定.

## UX

* Walking card (Google or Valhalla walk, next to 道案内を開始): 「🏃 快走」. It opens a small dialog with two rows, インターバル and タイム挑戦
  (each with a one-line summary from the settings; タイム挑戦 shows the target time of this route), the last used mode preselected
  (default インターバル), then 開始. 開始 does `RouteViewModel.startBrisk`: starts follow mode and the timer at the same instant and stores the
  mode as the preselected one for next time.
* Banner (`FollowBanner`): one extra line directly under the distance line (`BriskLine`, tag `brisk_line`).
  * インターバル: 「速く 2:10 · ⏱ 8:12 · 2セット」 / 「ゆっくり 0:45 · ⏱ 8:12」 (fast = bold orange, slow = green; sets only once one is done).
  * タイム挑戦: 「⏱ 3:12 · 目標 7:00 · +15秒 先行」 (green), 「−20秒 遅れ」 (orange), differences of a minute or more as 「−1分35秒」;
    on a red / purple stretch 「坂なので自分のペースで」 replaces the lead; before the first fix only 「⏱ · 目標」.
* Result card (`BriskResultCard`, bottom slot of `MapScreen`, first branch of the `when`; × and Back close it): タイム挑戦 「6:48 で到着 · 目標 7:00 · 平均 118 m/分 · 🎉 達成」 or 「… · あと 12秒」; ended early (終了 before
  arrival) 「3:20 で終了 · 目標 7:00 · 平均 90 m/分」 with no verdict; インターバル 「速歩 4セット · 合計 24:30 · 平均 95 m/分」.
  It appears on arrival (see "Arrival" below) or when follow ends in any way (終了, tab change). Since 0.4.5 the session is saved in the history (see "History").
* The screen stays on while the app is in front because `MapScreen` sets `keepScreenOn` for the whole of follow mode. With the screen
  off or in a pocket the walk goes on in the foreground service (see "Pocket mode").

## Settings (設定 → 快走)

| Setting | Range | Default |
|---|---|---|
| 最初に選ぶモード (also the last used one) | インターバル / タイム挑戦 | インターバル |
| 速く歩く時間 | 1–5 min, −/+ | 3 |
| ゆっくり歩く時間 | 1–5 min, −/+ | 3 |
| タイム挑戦の目標 | 10–50 %, −/+ in steps of 5 | 30 |
| バイブで知らせる | on / off | on |
| 声で知らせる | on / off | off |

`BriskSettings` clamps every value (also what is read back from DataStore). The settings are read when a workout starts; changing them during
one changes nothing.

## Clock and lifetime

* `BriskSession` (pure) takes the caller's monotonic time; `BriskRunner` passes `ElapsedClock` = `SystemClock.elapsedRealtime()` (a fake in
  tests). Wall-clock changes cannot disturb it. The session, the 1 s ticker and the result live in the app-scoped `BriskRunner` (`brisk`,
  `result` flows, which `RouteViewModel` re-exposes), so they survive recomposition, rotation, the screen going off and the activity being
  destroyed. Memory only; process death ends the workout without a record (accepted: no restore from disk).
* The ticker publishes a `BriskUi` snapshot every second and on every location fix; cues fire from the same call, so there is one source.
* The timer stops with follow: arrival -> result, `stopFollow` -> result with `arrived = false` (unless near the goal, see "Arrival"), a new
  plain `startFollow` drops session and result. 終了 in the notification does the same and ends follow mode too.
* **Manual pause** (一時停止 / 再開, notification and the banner's ⏸ button): `BriskSession.pause` / `resume`. The paused time counts nowhere
  (elapsed, interval schedule, lead, slope time), like the no-fix pause and in the same clock spans; the banner and the notification say
  「⏱ 8:12 · 一時停止中」. Fixes during a pause still move the position (and can end the walk at the goal); a running no-fix pause becomes
  part of the manual one, and 再開 restarts the no-fix clock, so a long pause is never counted twice nor turns into a no-fix pause.
* **No-fix pause**: once the first fix came, `BriskSession.NO_FIX_PAUSE_MS` (3 min) without a fix pauses the timer: elapsed, the interval
  schedule and the lead stand still, and the banner line is 「⏱ 8:12 · 位置が取れていません（一時停止中）」 (`BriskUi.paused`). The next fix resumes
  it; the time from 3 min after the last fix to the new fix never counts (it is also kept out of the slope time). Before the first fix there is no
  pause (GPS starting, or follow without location permission: the timer simply runs). Pauses are kept as clock spans so `finish` can take
  elapsed time at an earlier moment.
* Re-routes in follow mode (経由する, 経由地を指定, 「この坂を迂回」 → `restartFollow`) keep the session (see below).

## Pocket mode (issue #7)

The walk keeps timing, giving cues and detecting arrival with the screen off or the phone in a pocket.

* **Owner**: `service/BriskRunner` (Hilt `@Singleton`, main thread). `RouteViewModel.startBrisk` starts follow mode (banner) and then
  `BriskRunner.start`; the runner has its own `FollowProgress` for the route and its own location subscription (`LocationProvider.updates`)
  while a walk runs, and feeds `BriskSession` / `ArrivalTracker` from it, so arrival ends the walk even when no UI is alive. The ViewModel's
  follow collection only drives the banner (the fused provider merges the two requests). Re-routes go through `BriskRunner.reroute`.
  Follow mode without a 快走 never touches the runner: no service, exactly as before.
* **Service**: `BriskWalkService`, `foregroundServiceType="location"`, started by `AndroidBriskForeground` with `startService` right
  after the tap (the app is in front, as a location FGS requires) and promoted with `startForeground(…, LOCATION)`; stopped by the runner
  on arrival, 終了, a new follow or a new 快走. It holds no logic: the notification, a `PARTIAL_WAKE_LOCK` (at most 4 h, released when
  the walk ends) so that the 1 s ticker and interval cues keep their time while standing still without fixes, and the notification
  actions. Not `startForegroundService`: with a plain start a refused promotion cannot become the "did not call startForeground" crash.
* **Notification** (channel 「快走」, low importance, silent, ongoing, public on the lock screen): title 「快走中 · インターバル」 /
  「快走中 · タイム挑戦」 / 「快走 · 一時停止中」, text = the banner line (「速く 2:10 · ⏱ 8:12 · 2セット」, 「⏱ 3:12 · 目標 7:00 · +15秒
  先行」…), re-posted only when the text changes (about once a second). Actions 一時停止 / 再開 and 終了; a tap opens the app (the launcher
  intent of the singleTop activity), where the banner shows the walk. A new `RouteViewModel` (activity recreated while the walk went on)
  re-enters follow mode on the runner's tab and route.
* **Permissions**: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `WAKE_LOCK` (all in the manifest). No
  `ACCESS_BACKGROUND_LOCATION`: a location FGS started while the app is in front keeps getting fixes without it.
  * Notification permission: asked at the start of a 快走 (`MapScreen`, only with location permission). Denied: the service runs anyway
    (Android allows an FGS without the permission; only the notification is hidden), and a Toast says so once per screen
    (「通知が許可されていないため、快走の通知は出ません。画面を消しても計測と合図は続きます」).
  * No location permission: no service, the timer runs in the app only (the old behaviour; follow shows its no-permission text).
  * Android refuses the start (`BackgroundServiceStartNotAllowedException`, `ForegroundServiceStartNotAllowedException`,
    `SecurityException`): caught, the walk goes on in the app only and a Toast says 「画面を消すと快走が止まることがあります…」
    (`BriskNotice.NO_BACKGROUND`).
* **Lifetime**: the activity being destroyed does not end a walk held by the service; without the service, `RouteViewModel.onCleared` ends
  it (saved, like 終了). Process death loses it.
* Tests: `BriskRunnerTest` (service started with the walk and stopped at its end, never for plain follow, refusal hint, fixes with no UI
  ending the walk at the goal, notification actions, the banner button), `BriskWalkTest` (pause accounting), `BriskWalkUiTest`.

## Arrival (`ArrivalTracker`, tests `ArrivalTrackerTest`)

Follow's `arrived` (within 15 m along the line, ≤ 40 m off it, no 経由 stop ahead) missed real arrivals: GPS error of 10–30 m in a city, a
Google route ending on the road rather than at the entrance, a user walking indoors, a 経由 stop next to the goal never "reached", and
location updates stopping with the screen off, so the 快走 timer kept running after arrival. `ArrivalTracker` (pure, one per 快走, created in
`startBrisk`) is fed every fix (`onFix(position, route end, FollowState, now)`) and 終了 (`onStop(now)`); it only ends the **快走**. The follow
banner keeps the old rule.

| Constant | Value | Meaning |
|---|---|---|
| `AT_GOAL_M` | 30 m | straight-line distance to the route's last point that is arrival, whatever the snap offset |
| `NEAR_M` | 50 m | the first fix this close is `firstNear`; it also starts the linger clock |
| `NEAR_KEEP_M` | 70 m | the linger clock survives jitter up to here; beyond, it restarts at the next fix within 50 m |
| `LEFT_M` | 100 m | further away: `firstNear` is forgotten (the user left) |
| `LINGER_MS` | 30 s | near this long without reaching 30 m is arrival |
| `STOP_NEAR_M` | 100 m | 終了 with the last fix this close is arrival |
| `ROUTE_LEFT_M` | 150 m | on the line (offset ≤ 40 m) with more than this still to walk: never near (a route passing the goal across a river first) |
| `STOP_AT_GOAL_M` | 40 m | a pending 経由 stop this close to the goal, or to a user within 30 m of the goal, does not block arrival |

Rules, checked on every fix in this order:

1. **At the goal**: follow's `arrived`, or within 30 m in a straight line with no blocking 経由 stop -> arrival. Time counts up to this fix if
   `firstNear` was at most 30 s earlier (one walk-in), else up to `firstNear` (simple rule, no interpolation).
2. **Lingering**: near (≤ 50 m, kept up to 70 m) for 30 s without rule 1, no blocking stop -> arrival, time up to `firstNear`.
3. **終了** (`stopFollow`, also a tab change): last fix within 100 m (and not on a far stretch of the line, `ROUTE_LEFT_M`) -> arrival, time up
   to `firstNear` if there was one, else now. A pending stop does not matter here: the user chose to stop at the goal.

An arrival finishes with `BriskSession.finish(now, arrived = true, atMs, endAlongM = route total)`: elapsed, the interval sets and the タイム挑戦
lead are all taken at `atMs` (clamped to the last re-route and now), the distance is the route total. A re-route whose end moved more than 30 m
starts the tracker afresh. The tracker is pure and owned by `BriskRunner` (see "Pocket mode").

## Interval mode

`IntervalSchedule(fastSec, slowSec)`: fast phase first, then slow, repeating, no warm-up. Phase `i` is `2 × cycle + (0 fast | 1 slow)`.
`completedSets` = fast phases already finished (the running one does not count). The first update after the start gives the FAST cue; every
phase change gives one cue (SLOW after the fast phase, FAST after the slow one); a long gap between ticks gives one cue for the current phase only.

## Time challenge: the pacing math (`TimeAttackPlan`)

* Google time `D` = `Route.durationSec` (else minutes × 60); goal `g` = percent / 100; headline target `T = D × (1 − g)`.
* The route is cut at the `SlopeProfile` span borders (and, since issue #4, at its 10 m sample borders) into pieces, each classified:
  * **FREE**: `STEEP_UP` (red) and `STEEP_DOWN` (purple). No target. Time spent there is cut out of the judgement. Kept with the
    Tobler model: brisk walking up a red hill at a target pace is not something to push, and the banner's 「坂なので自分のペースで」 stays.
  * **SOFT**: `UP` (orange, not red); **NORMAL**: everything else. With height samples both are paced the same way (below); the class
    only matters for the fallback.
* **Continuous pacing (issue #4, `TimeAttackPlan.continuous`)**: each counted piece gets weight `w = f(s)`, Tobler's time factor of the
  grade of its 10 m sample (`docs/HILLS.md`, "Tobler time model"): about ×1.15 at +4 %, ×1.23 at +6 %, ×1.32 at +8 %, ×0.84 at −5 %
  (a gentle descent asks for a quicker pace), ×1 on the flat and at −10 %. The Google time `D` is spread over the route by the same
  weights, so FREE metres get their Tobler share of `D` as the nominal allowance `A = D × W_free / W_all` (W = Σ length × w). The flat
  pace `a` solves `a × W_counted + A = T`; the target of a piece is `a × w × length`. If `a <= 0.3 × D / W_all` (a route that is
  almost all slope) it falls back to `D / W_all × (1 − g)`. `normalSecPerM` is `a`.
* **Fallback** (a profile without samples, e.g. built in older tests; real profiles always have them): the old binary classes, SOFT
  target pace = normal × (1 + g / 2) ("pace slowed by half the goal"), NORMAL × 1, FREE allowance at the plain Google pace `D / L`, and
  `a` solving `a·N + a·(1 + g/2)·S + (D/L)·F = T` (N, S, F = normal / soft / free metres). `BriskWalkTest` covers this path unchanged;
  `TimeAttackToblerTest` covers the continuous one. Compared with the old SOFT rule (×1.15 at the default 30 % goal for any orange
  metre), a 4 % slope gets the same relief and an 8 % one about twice as much; gentle descents now ask for more speed.
* `countedSecAt(x)` = target seconds of the counted (non-FREE) metres up to `x`; FREE metres add 0.
* The lead (positive = ahead) at distance `x`: `carry + countedSecAt(x) − (elapsed − timeOnFreeStretches − planStart)`.
  Time on FREE stretches is measured by `BriskSession.advance`: each interval since the last call is added when the last known position was on a
  FREE piece. Fixes come about every second, so the error is small; with a long gap the whole gap counts as slope.
* No fix yet -> no lead (no "behind" while the GPS is still starting). Standing still loses the lead second by second on a normal piece (the
  ticker recomputes from the clock); on a FREE piece nothing is shown and nothing is lost.
* Arrival verdict: lead at the end >= 0 -> 達成, else 「あと N秒」 (rounded up). Slope time is excluded, so the raw time can be above the
  headline target and still be 達成; the card shows the raw time.
* Average pace on the card = metres walked ÷ raw elapsed minutes (distance of all routes of the session).

### Cues (`BriskBuzz`, `BehindAlarm`)

| Cue | When | Pattern |
|---|---|---|
| FAST | interval: a fast phase starts (also the start) | three short pulses |
| SLOW | interval: a slow phase starts | one long pulse (700 ms) |
| BEHIND | time challenge: lead first at or below −30 s | one short pulse |
| CAUGHT_UP | after BEHIND, the lead is back at 0 or more | double pulse |

Hysteresis: after BEHIND nothing buzzes again until CAUGHT_UP (which re-arms), so hovering around −30 s is quiet. A null lead (slope, no fix)
changes nothing. Vibration is `VibratorManager` (minSdk 33, `VIBRATE` permission is normal and needs no prompt) behind the `BriskVibrator` interface.

### Voice cues (issue #6)

Spoken with Android `TextToSpeech` in ja-JP (no dependency), for use with earphones. Setting 設定 → 快走 → 「声で知らせる」 (DataStore
`brisk_voice`), **default off**: no decision was taken to speak out loud by default (a phone that suddenly talks on the street is a
surprise), so the user opts in. Independent of バイブで知らせる: both, either or none. Read when the workout starts, like the other settings.

| Vibration cue | Spoken (`res/values/strings.xml`, `brisk_voice_*`) |
|---|---|
| FAST at the start | 「速く歩きましょう」 |
| FAST after n sets | 「n セット完了。速く歩きましょう」 (`2セット完了。…`) |
| SLOW | 「ゆっくり歩きましょう」 |
| BEHIND | 「30秒遅れています」 (`BehindAlarm.BEHIND_SEC`) |
| CAUGHT_UP | 「目標ペースに戻りました」 |

* **Same moments**: `BriskRunner.publish` passes the same `BriskUpdate` to the vibrator and to `BriskVoice.cuesFor` (pure, `core/`, tests
  `BriskVoiceTest`), which maps each `BriskBuzz` to one `BriskVoiceCue` (kind + number) in the same order. So the hysteresis, the long-gap rule
  and "no cue before the first fix" apply to voice as well. No extra cues (no 3-2-1 countdown, no 「あと30秒」 before a phase change).
* **Engine** (`platform/voice/AndroidBriskSpeaker`, behind `BriskSpeaker`, Hilt singleton, application context only): `prepare()` when a
  workout with voice starts (init is asynchronous, no ANR; a cue that arrives during init is kept for up to 4 s and spoken when ready),
  `shutdown()` when it finishes (arrival, 終了) or is discarded (a new plain follow). Owned by `BriskRunner`; it depends on neither the
  ViewModel nor an Activity, so it keeps speaking with the screen off.
* **Fallback**: engine init failure, no engine, `LANG_MISSING_DATA` / `LANG_NOT_SUPPORTED` for Japanese, or any engine exception → silent for the
  rest of the walk; the vibration is unaffected. Nothing is shown to the user (the setting's note says it needs Japanese voice data).
* **Audio**: attributes `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` / `CONTENT_TYPE_SPEECH`; audio focus `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`
  (music ducks) requested before an utterance and abandoned when the engine reports it done, failed or stopped (queued cues share one focus).

### Re-routes

`restartFollow` -> `BriskSession.reroute(now, plan of the new route)`: the new route starts at the live position, so its own `D'` and length are the
remaining trip. The current lead is carried over (`carry`), the along-distance restarts at 0 (the walked distance is added to the total), and the
headline target becomes `elapsed now + carry + D' × (1 − g)`: arriving then ends the walk on schedule. Free time already measured stays excluded.
If the new route has no slope profile every piece is NORMAL. In interval mode only the distance is carried.

## History (0.4.5, user request 2026-11-21 item 20)

* **Saved**: when the result card appears (arrival or 終了) and the walk lasted at least 60 s (`BriskHistory.MIN_SAVE_SEC`), `BriskRunner`
  inserts one row in Room `brisk_records` (database version 4, `MIGRATION_3_4`): `startedAt` (wall-clock epoch ms), `mode`, `durationSec`, `distanceM`,
  `avgMPerMin`, `targetSec` / `achieved` / `endedEarly` (タイム挑戦), `fastSets` / `fastSec` (インターバル), `fromName` / `toName` (display names of the
  route ends; a Google place is stored as `gp:<place id>` and named on screen only, see `PlaceStorage`). No polyline. Local only.
* **Code**: pure aggregation in `core/route/walk/BriskHistory.kt` (tests `BriskHistoryTest`: this week Mon–Sun and this month in JST, grouping by
  date, best per route pair, date / distance labels); `data/local/BriskRecords.kt` (entity, DAO, `BriskRecordRepository`);
  `ui/route/BriskHistoryScreen.kt` + `BriskHistoryViewModel`.
* **Screen 「快走の記録」** (`Destinations.BRISK_HISTORY`): from 設定 → 快走 → 「記録を見る」 and from the result card (「記録」). The weekly 速歩 goal card (see "Weekly goal"), then summary cards 今週 / 今月
  (回数, 合計時間, 合計距離, 速歩セット), then the list newest first under date headers: 「インターバル · 24:30」 / 「タイム挑戦 · 6:48 / 目標 7:00」,
  a detail line 「16:30 · 1.9 km · 速歩 4セット」 or 「… · 🎉 達成」 (「未達成」, 「途中で終了」), and 「自宅 → まいばすけっと」 when names exist.
  Long-press (or swipe left) → confirm → 削除; overflow 「すべて削除」 with confirm.
* **Names for 現在地 / pins**: at save time an end without a place id is named from its coordinate (the walk line's end) by `core/route/walk/NearbyNaming`: nearest マイプレイス label within 200 m (e.g. 自宅), else the nearest favourite or named end of recent route history within 150 m, else null. Stored data only, no API call.
* **自己ベスト**: only a タイム挑戦 that reached the goal (not 終了 early) on a route with both names counts; the fastest per (from, to) pair carries the
  badge. The result card shows 「自己ベスト更新！」 when the new time is strictly faster than the earlier best of the same pair (the first
  walk of a pair is not an update). The card updates a moment after the save.

## Weekly goal (issue #5)

* 能勢式 interval walking aims at 速歩 of 60 min or more per week (about 15 min a day on 4 days or more). 「快走の記録」 shows it as the
  first card, above 今週 / 今月: 「今週の速歩 38/60分」, a bar (filled at 60), 「🎉 今週の目標を達成」 once reached, the three earlier weeks
  (「11/17〜 62分 ✓」) and a hint that 速歩 should feel 「ややきつい」. The goal is the constant `BriskWeeklyGoal.GOAL_MIN` (60); a setting may
  come later.
* **Code**: pure `core/route/walk/BriskWeeklyGoal.kt` (tests `BriskWeeklyGoalTest`), card `WeeklyGoalCard` in `BriskHistoryScreen.kt`. No
  new column or table: it is computed from `brisk_records`.
* **Weeks**: ISO weeks, Monday 00:00 to the next Monday, in the **device's time zone** (`ZoneId.systemDefault()`, passed in so tests fix it;
  the older 今週 / 今月 cards still use JST, the same in Japan). A record counts in the week of its start time. Minutes are rounded down
  from the week's total seconds.
* **What counts as 速歩**:
  * インターバル: the stored `fastSec` (seconds in fast phases, `IntervalSchedule.fastSecUpTo`). A walk ended early counts the fast time
    walked up to 終了, including the unfinished fast phase; never more than the walk's duration.
  * タイム挑戦 (decision): the **whole duration** counts, whether reached, missed or ended early. The mode has no fast / slow phases and
    asks for a pace 10–50 % above Google's walking time for the whole route, so it is brisk walking throughout. Time on red / purple slope
    stretches (paced freely) is included because it is not stored; the card's hint says タイム挑戦 counts in full.

## Profile and target speeds (issue #8)

Optional 設定 → 快走 → 「あなたについて（任意）」: 年齢 (10–99), 性別 (男性 / 女性 / 答えない), 身長 (100–220 cm). Local only (DataStore keys
`profile_age`, `profile_sex`, `profile_height`; no Room change), never sent anywhere, not in the JSON backup file (settings are not part
of it) and not in Android backup (`allowBackup=false`, everything excluded). 「削除」 removes all three. Only the age changes behaviour;
the height is stored for a later cadence hint and is unused. **Without an age nothing changes: every number is as before.**

* Code: pure `core/route/walk/WalkingProfile.kt` (`WalkingProfile`, `ProfileSex`, `WalkingTargets`; tests `WalkingProfileTest`),
  `RouteSettingsRepository.walkingProfile` + setters, `ProfileSection` in `SettingsScreen`.
* **Table**: Bohannon & Andrews 2011 comfortable speed by decade and sex, linear interpolation between decade midpoints (25, 35, … 75, 90),
  flat outside; sex skipped = average of both columns. Maximum speed: Bohannon 1997 (20s–70s, the 70s value is held beyond).
  Cells come from a secondary site and are **not checked against the papers**; Western laboratory data, Japanese older adults may be slower.
* **Heuristics (untuned, not published; named constants in `WalkingTargets`)**: 速く歩く目安 = 1.25 × comfortable (1.15 × under 40),
  clamped to 1.1–1.9 m/s; ゆっくり歩く目安 = 0.7 × comfortable; タイム挑戦 default percent 25 (< 40) / 20 (40–64) / 15 (65–74) / 10 (75+),
  capped so that an assumed Google speed of 1.3 m/s ÷ (1 − percent) stays within 0.8 × the age's maximum speed (rounded down to a multiple of 5,
  then clamped to the setting's 10–50 %, so the floor wins). All need tuning on the phone.
* **What it seeds**: (1) the タイム挑戦 goal percent, only while the user has not set one (`brisk_goal_percent` absent): the repository
  returns the seeded value instead of 30; once the user presses − / + their value is stored and stays, also after 「削除」. (2) The pace
  guidance shown in the profile block (速く / ゆっくり km/h). The Tobler model and the タイム挑戦 maths still scale by Google's time and are
  not changed (they never used a user flat speed).
* **History**: with at least 5 reached タイム挑戦 (not ended early; newest 10 used) the median `avgMPerMin` replaces the table value of 速く歩く目安
  (clamped 1.1–1.9 m/s); from age 65 it is never above the table value (it may lower it). Shown as an extra line; it does not change the goal
  percent. Whole-route averages include slopes and stops, so it is rough.
* Texts say the numbers are averages-based estimates, to keep a "talk test" intensity and to ask a doctor with a heart condition first.
* Not built: a one-time prompt at first use of 快走 (the block is in 設定 only), a cadence hint from the height, applying the pace to the
  interval cues.

## Limits and not verified

* Nothing has run on a device: vibration strength and patterns in a pocket, GPS cadence, the 1 s ticker with the screen on, the dialog layout.
  Pocket mode neither: fixes and cues with the screen off for a whole walk, the notification and its actions on the lock screen, OEM battery
  savers (some kill or freeze foreground services; the user may need to exempt the app), Doze with the wake lock.
  Voice cues neither: the Japanese voice of common engines, ducking with music apps, the fallback on a device without Japanese data.
* Without location permission, or when Android refuses the foreground service, the walk runs in the app only: with the screen off Android may
  stop location updates and the ticker; cues then stop. After 3 min without a fix the timer pauses (see "Clock and lifetime") and resumes
  with the next fix.
* Slope classification and the Tobler pacing come from DEM heights (`docs/HILLS.md`); a route without a profile is all NORMAL (flat pace).
  Tobler is a hiking average, not tuned for brisk city walking; the relief on climbs needs checking on the device.
* Arrival near the goal (`ArrivalTracker`) is tuned from the owner's report, not from logged walks: 30 m / 50 m / 30 s may still end a walk
  early beside the goal or late in a deep building. 終了 further than 100 m from the goal gives no verdict.
* The no-fix pause still excludes stretches without any fix (tunnels, indoors, or no service): those minutes do not count.
* A brisk walk is an exercise aid, not medical advice; the 3 / 3 minute default is the usual 能勢式 rhythm without the warm-up.

## Next options (not built)

* **Pocket mode**: built (see "Pocket mode"). Options left: restoring a walk after process death, a chronometer in the notification.
* **Voice cues**: built (see "Voice cues"). Options left: a 3-2-1 countdown before a phase change, 「あと30秒」 in a phase.
* **History on other devices**: the history is local only; it is not part of the backup file either. Add it there if users want to move it between devices.
* Warm-up / cool-down slow phase, a total workout length (e.g. stop after 5 sets), a pace in the 速く phase from GPS speed.
