# LateMeter decisions

A short log of the important decisions: what was chosen, what was rejected and
why. Code-level details are in the Git history.

## Design (documents in docs/)
- **The delay is not stored in the database; it is computed by `delay()`.**
  Rejected: a delay_sec column. Reason: it duplicates data that could get out of sync.
- **Scheduled time is stored as seconds since midnight.**
  Rejected: the TIME type. Reason: GTFS writes trips after midnight as 25:10:00.
- **Trips are never deleted; they become `active = false`.**
  Reason: old observations point to them (ON DELETE RESTRICT).
- **The key of stop_times is (trip_id, stop_sequence), not (trip_id, stop_id).**
  Reason: a loop line passes the same stop twice.
- **Patterns: Strategy (DelayEstimator) and Adapter (RealtimeFeed).**
  Reason: an interchangeable way of estimating; the ЦГМ data format does not
  reach the business logic.
- **The delay is measured from vehicle positions, not from arrival predictions.**
  Reason: a prediction is ЦГМ's own calculation; we record what really happened.
- **Tables have internal numeric keys; GTFS ids are separate unique columns.**
  Rejected: GTFS ids as primary keys. Reason: long text that depends on an
  external system.
- **An observation points only to stop_times.**
  Rejected: route_id and stop_id columns in it. Reason: they depend on the trip,
  which would break third normal form.
- **The last position of each vehicle is kept in memory, not in the database.**
  Reason: it is temporary state; a restart loses at most one arrival.

## Rules agreed before the import and the analysis
- **Day type is a column in trips.**
  Rejected: copying the GTFS calendar tables. The rule that decides the type was
  changed in step 4.
- **A re-import updates and adds; a trip missing from the new timetable becomes
  inactive.** This replaces the E/R document, which says the timetable tables
  "are replaced". Reason: observations point to the old rows.
- **A failed download, an empty ZIP or no tracked line at all stops the import.**
  Reason: otherwise one bad file would deactivate every trip. If only some
  tracked lines are missing, the import logs a warning and continues.
- **Arrival at stop N is the first STOPPED_AT snapshot for N; if there is none,
  the first snapshot heading to N+1.** Skipped stops are not recorded.
  Limitation: in the second case the delay may come out slightly larger.
  (replaced on 2026-12-17 – see "Step 5: check of the real-time feed")
- **Arrival is not detected by distance if the feed provides
  current_stop_sequence (to be checked in step 5).** This replaces the distance
  fallback in the project proposal.
  (replaced on 2026-12-17 – see "Step 5: check of the real-time feed": the feed has no
  current_stop_sequence, so the change of stop_id is used; still not the distance)
- **The service date is start_date from the feed, otherwise the closest date by
  timetable.**
- **Line statistics are grouped by scheduled hour (0–23).**
- **The realistic timetable groups by line, stop, hour and day type, and needs at
  least 3 observations.** It offers the median or the 90th percentile; the
  percentile is set in the configuration.
  (replaced on 2026-12-21 – see "Realistic timetable: by trip only")
- **The ranking uses the median of the absolute delay.**
  Reason: early and late arrivals must not cancel each other out.
- **The demo mode replays recorded JSON snapshots with a reduced GTFS ZIP and a
  local copy of Chart.js.** Reason: the demo must work without internet.

## 2026-12-16 – Step 1: skeleton
- **The application always runs in Europe/Sofia (set in `main()`).**
  Reason: Windows set to Europe/Kiev sent the old zone name to PostgreSQL, which
  refused the connection; besides, the data is in Sofia local time.
- **JUnit only (Jupiter 6.1.3, the version managed by Spring Boot 4.2), no
  spring-boot-starter-test.** The project proposal says JUnit 5.
  Rejected: Mockito. Reason: tests use in-memory repositories, no database.
- **The database password is in `.env`; only `.env.example` is in the repo.**

## 2026-12-17 – Step 2: model and estimators
- **Scheduled time is turned into an instant by the GTFS "noon minus 12h" rule.**
  Rejected: midnight + seconds. Reason: on DST change days it is off by an hour.
- **The percentile uses the nearest-rank method.**
  Reason: the result is always an actually observed delay.

## 2026-12-17 – Step 3: repositories
- **The time zone is defined only in `ServiceTime.SOFIA`.**
  Rejected: a setting in application.yml. Reason: main() needs it before Spring
  starts, the model has no Spring, and the zone is the meaning of the data,
  not a setting.
- **Repositories never compute the delay in SQL; it comes only from `delay()`.**
  Reason: one rule everywhere, including on DST change days.
- **Integration tests use a separate schema, `latemeter_it`, run with `-Pit`.**
  Rejected: running them in CI against a database. Reason: CI stays fast
  and simple. The separate schema keeps the collected data in public untouched.
  (replaced on 2026-12-25 – see "Step 12: CI that tests, builds and publishes the image": CI runs
  them against a PostgreSQL container of its own)
- **One abstract `RepositoryContract` runs against both memory and PostgreSQL.**
  Reason: it proves the in-memory repositories behave like the real ones.
- **A duplicate observation is skipped (ON CONFLICT DO NOTHING).**
  A foreign key violation still throws – that is a real bug.
- **Batch insert uses `JdbcClient.batch()`.**
  Rejected: `JdbcTemplate.batchUpdate` in chunks. Reason: deprecated in Spring 7.1.

## 2026-12-17 – Review before step 4
- **Everything in the project is in English, including comments and error
  messages.** Exception: the comments in `V1__init.sql` and its copy in docs/ stay
  in Bulgarian. Reason: Flyway's checksum covers comments too, so editing an
  applied migration would stop the application at startup.
- **`TZ` in compose.yaml stays, as an exception to "the time zone is defined only
  in `ServiceTime.SOFIA`".** Reason: it is the time zone of the database
  container, which cannot read a Java constant.
- **The interface is in Bulgarian and English, with a BG/EN switch.** Bulgarian is
  the default and the choice is remembered in the browser. The translations are two
  dictionaries (bg and en) in the static page. Stop names come from ЦГМ and are not
  translated. Text for developers (code, comments, logs, exceptions) stays in
  English only.
- **The API returns data and error codes (e.g. NOT_ENOUGH_DATA), not sentences.**
  Rejected: ready-made text from the API. Reason: the page translates the codes,
  so all translations are in one place and the API does not depend on the language.

## 2026-12-17 – Step 4: check of the real GTFS feed
Compared 12 editions: 4 June, ten from 6 to 17 December (Mobility Database,
mdb-2848) and the current one of 17 December.

| Tracked lines | Trips kept with the same trip_id | Changed times | Changed or missing stops |
|---|---|---|---|
| 6 Dec → 17 Dec | 3345 of 3345 | 0 | 0 |
| 4 June → 17 Dec | 1236 of 3448 | 0 | 0 |

Every trip_id ends with its service_id, so a new timetable seems to get new trip
ids. This is a conclusion from the data, not a promise by ЦГМ.

- **No V2 migration: the scheduled time is not copied into arrival_observations.**
  Rejected: a scheduled time column there. Reason: it would duplicate data and break
  third normal form because of a case that was not found. If a known trip ever comes
  with a changed time or without a stop, the import logs a warning.
- **Day type: WEEKEND if more than half of the service's dates are Saturday or
  Sunday, otherwise WEEKDAY; the analysis takes it from the trip, not from the date.**
  Rejected: "only on Saturday and/or Sunday". Reason: weekend services also run on
  public holidays such as 24 and 25 December, so every trip would become WEEKDAY.
  For the tracked lines the weekend share is either 0% or 89–92%. This replaces the
  limitation in the E/R document that a holiday counts as a weekday.
- **Only services that run in the next 7 days and have more than one date are
  imported.** Reason: the feed also holds future and one-day timetables, which would
  appear on top of each other (4879 trips for the tracked lines, 3119 after the
  filter). Limitation: no delays are recorded on days with a one-day timetable
  (31 December for some lines, 1 January for all of them).
  (replaced on 2026-12-23 – see "Import: services of the next 30 days with at least 5 dates")
- **The import runs at startup and every day at 04:30.** Reason: ЦГМ publishes the
  timetable at about 03:30, and the 7-day window has to move.
  (the window replaced on 2026-12-23 – see "Import: services of the next 30 days with at least 5
  dates"; the daily import stays)
- **A line without trips is not imported.** Reason: the feed has a second, empty
  trolleybus 6 (TB33).

## 2026-12-17 – Step 4: import
- **The whole file is read and checked before the transaction starts; all changes
  are then made in one transaction.** Rejected: one transaction around the download
  too. Reason: it would hold a database connection while waiting for the network.
- **A failed import is logged and the application keeps running.** Reason: the last
  successfully imported timetable is still usable.
- **The CSV files are read by a small class of our own.** Rejected: a CSV library.
  Reason: only quoted fields are needed, and it is about 100 lines with tests.
- **calendar.txt stops the import with an error.** Reason: ЦГМ uses only
  calendar_dates.txt; ignoring a new calendar.txt would silently lose trips.

## 2026-12-17 – Step 5: check of the real-time feed
187 downloads between 22:28 and 23:02, about 280 vehicles in each, 37–40 of them on the
tracked lines in the downloads that were counted. This is evening data; a daytime check
is still to be made.

| Question | Result |
|---|---|
| trip_id, route_id, stop_id, vehicle timestamp | always present |
| current_stop_sequence, start_date | never present |
| current_status | always IN_TRANSIT_TO, never STOPPED_AT |
| trip_id on the tracked lines | always found in the imported timetable |
| How often a vehicle reports | about every 5 seconds |
| Change of stop_id | 709 changes, all to the next stop of the trip |
| Distance to the old stop at the change | before: 30 m or more; after: median 11 m |
| Tracked trips that pass a stop twice | none |

So stop_id is the next stop, and it changes when the vehicle comes within about 30 m of it.

- **Arrival at stop N is the first snapshot in which stop_id changes from N to N+1.**
  The stop sequence comes from stop_id and the timetable. Rejected: the first STOPPED_AT
  snapshot. Reason: ЦГМ never sends it, so that code would never run.
- **An arrival is recorded only if the change itself was seen.** Not recorded: skipped
  stops, the first snapshot of a trip, and a change after more than 60 seconds without
  news from the vehicle. Reason: the moment of arrival would be a guess.
- **The first and the last stop of a trip are not recorded.** A trip appears in the feed
  already heading to its second stop, and after the last stop the vehicle disappears or
  starts another trip. Rejected: "disappeared = arrived at the last stop". Reason: a lost
  signal would look like an arrival.
- **If a stop is in the trip twice, the next sequence after the last known one is used;
  if it is still unclear, the stop is skipped with a warning.** No tracked line needs this
  today; a future one may.
- **The service date rule stays: start_date, otherwise the closest by timetable.** Today
  only the second half is used, because the feed has no start_date.
- **The feed is downloaded every 15 seconds.** Rejected: 5 seconds. Reason: three times
  the traffic for a precision that does not matter for delays in minutes.

## 2026-12-17 – Step 5: collection
- **Library: gtfs-realtime-bindings 0.2.0, the official one from MobilityData.**
  Its protobuf-java version is managed by Spring Boot.
- **Adapter: RealtimeFeed (Target), GtfsRealtimeClient (Adaptee), GtfsRealtimeFeedAdapter.**
  Reason: the protobuf classes stay in the data layer.
- **VehicleSnapshot also has the line's GTFS id.** Reason: most vehicles in the feed are on
  lines we do not track; without it they would all be counted as unknown trips.
- **A trip that is missing from the downloads is forgotten after 60 seconds, the same limit
  as for silence.** Rejected: forgetting it at once. Reason: in the evening recording 8 trips in
  the whole network (none on the tracked lines) disappeared and then returned; forgetting
  such a trip at once would lose its next arrival. "Now" is the newest vehicle timestamp, not the clock, so that
  recorded data works too.

## 2026-12-19 – Step 5: daytime check
Saturday 13:02–13:14: the application ran for 10 minutes while 132 snapshots were recorded
separately every 5 seconds. Every service of the tracked lines that runs today is a weekend
service (89–93% weekend dates); there is no one-day or holiday service.

| Question | Result |
|---|---|
| Vehicles per download | 382–403 in all, 50–54 on the tracked lines |
| current_stop_sequence, start_date, STOPPED_AT | never present, as in the evening |
| Unknown or inactive trips on the tracked lines | none; all 66 trips seen are WEEKEND |
| Change of stop_id | 288 changes, all to the next stop of the trip |
| Distance to the old stop at the change | before: median 48 m (3 of 286 at 12–15 m, all tram 11); after: median 18 m |
| Arrivals stored by the application | 292 on all nine lines, all WEEKEND, none at the first or last stop |
| Stored vs. recorded separately | all 273 arrivals in the common window stored, none extra; the stored moment is 0–15 s later |
| Delay | −2.3 to +13.1 min, median +2.4 min |

The evening conclusions hold. The distance is less regular than in the evening, so
"within about 30 m" is only approximate; no rule depends on it.

## 2026-12-21 – Step 6: analysis services
- **Line statistics always have all 24 hours for both day types, and need 3 observations,
  as the other two use cases.** An hour with 0–2 observations is NOT_ENOUGH_DATA with the
  count. Rejected: a median from any number of observations. Reason: a median of one or
  two delays is misleading. All 24 hours stay, because a chart needs the whole 0–23 axis.
- **The ranking also needs 3 observations; lines with fewer come last with
  NOT_ENOUGH_DATA.** Ties keep the order of application.yml. Rejected: leaving such lines
  out. Reason: a tracked line must not disappear from the list silently.
- **The realistic timetable has one row per active trip of the chosen day type.** The
  estimate of a row comes from its group (line, stop, scheduled hour, day type), using all
  observations in the period, including those of inactive trips. Rejected: one row per line
  and hour. Reason: the project proposal promises the scheduled and the expected time of
  every trip.
  (the estimate of a row replaced on 2026-12-21 – see "Realistic timetable: by trip only")
- **The caller passes the DelayEstimator to the realistic timetable.** This is the classic
  Strategy: the client chooses the strategy, the context only uses it. The API will choose
  between the beans `medianEstimator` and `percentileEstimator`. Rejected: an enum and a map
  of estimators inside the service. Statistics and ranking always use the median.
- **The expected time is a clock time: 25:10 with a 3-minute delay is 01:13.**
  Reason: the passenger reads a clock, and a timetable time cannot be negative (00:00:30
  one minute early).
- **The day type and the line of an observation come from `TripRepository.findByIds` and
  `RouteRepository.findAll`.** Rejected: a new query that returns observations together with
  line and day type. Reason: the existing queries stay the only ones that read observations.
  (partly replaced on 2026-12-23 – see "Realistic timetable: why a trip has no data": a new query,
  `findByTrips`, reads the observations of a few trips; line and day type still come as above)
- **The percentile is `latemeter.analysis.percentile` (90).** A value outside 0–100 stops
  the application at startup.

Read-only check against the 13,395 arrivals collected on 19 December (all WEEKEND), with
the services wired by the real `AnalysisConfig`:

| Question | Result |
|---|---|
| Tram 20 by hour | WEEKEND hours 12–22 have 7–216 observations, medians +0:41 to +7:35; all WEEKDAY hours are NOT_ENOUGH_DATA |
| Stop 1806, trolleybus 5, 13:00–14:00 | 3 observations: +1:53, +1:54, +3:37 → median +1:54, 90th percentile +3:37 (checked by hand in SQL) |
| Stop 1806, WEEKEND | 169 trips, 81 with an estimate; trolleybus 7 has only 2 observations per hour |
| Ranking | trolleybus 6 first (+1:14), bus 604 last (+4:40) |
| Time per call | 0.2–0.4 s |

## 2026-12-21 – Step 7: REST API
- **Query parameters arrive as text and are read by our own code (`RequestParameters`).**
  Rejected: Spring binding to LocalDate and int, with a handler for Spring's exceptions.
  Reason: every wrong value gets our code and the parameter's name, and the tests cover it
  by calling the controllers as plain objects, without spring-test or MockMvc.
- **Errors are `{"code": ..., "parameter": ...}`; a wrong part of the path is 404, a wrong
  query parameter 400.** So a stop id that is not a number is UNKNOWN_STOP, and a vehicle
  type that does not exist is UNKNOWN_LINE. A blank parameter counts as missing, as an empty
  field of a form.
- **Default period: 28 days up to today, both ends included.** Only `to` given: the 27 days
  before it; only `from` given: up to today. More than 366 days is INVALID_PERIOD.
  Reason: four whole weeks have every day of the week the same number of times.
- **Times are written by our code as clock times "HH:MM:SS"; the timetable's 25:10:00 is
  01:10:00.** The rows keep the timetable order, so a night trip stays last. Rejected: the
  GTFS form 25:10:00. Reason: the passenger reads a clock, and the scheduled and the expected
  time are then in the same form.
- **delaySeconds is rounded to the nearest second, half up; the expected time is rounded the
  same way.** Reason: the median of two delays can end in half a second, and the two numbers
  must agree.
- **Every answer repeats the period, day type and mode it used.** Reason: the page must show
  what the defaults were.
- **StopController is the Strategy client: it gets both estimator beans by `@Qualifier` and
  chooses by `mode`.**
- **The tracked lines reach the API as a `TrackedLines` bean, and the stop search goes
  through `StopService`.** Rejected: controllers that read `LateMeterProperties` or call the
  repositories. Reason: the layers do not depend on config, and api calls only service.
- **Stop search: stops of active trips whose code is the query or whose name contains it,
  case ignored, at most 20.** A matching code comes first, then the name in code point order
  (`COLLATE "C"`), the same order as in memory. `strpos` instead of LIKE, so % and _ are plain
  characters. Active trips are only those of the tracked lines, because the import keeps only them.
- **The stop in the URL is the internal id from the search.** Rejected: the stop code.
  Reason: it is not unique in the schema.
- **Jackson 3 (Spring Boot 4.2) is used with its defaults.** java.time is built in and a
  LocalDate is written as "2026-12-21"; null fields are written (`"delaySeconds": null`). The
  default `SORT_PROPERTIES_ALPHABETICALLY = true` does not reorder records: their fields come in
  declaration order (checked on the running application).

Check on the running application (port 8081), with the data of 19–21 December:

| Question | Result |
|---|---|
| `/api/lines` | the nine lines in the order of application.yml |
| `/api/stops?query=1806`, `?query=септ` | stop 1806; the three stops "УЛ. 6-ТИ СЕПТЕМВРИ" |
| Tram 20 by hour, default period | 24 hours per day type; WEEKEND 11 hours OK, WEEKDAY 1 (the morning of 21 Dec) |
| Stop 1806, WEEKEND, 19 Dec | 169 rows, 81 OK; trolleybus 5 at 13:03: median 114 s, percentile 217 s, as in step 6 |
| Ranking, 19 Dec | trolleybus 6 first (75 s), bus 604 last (280 s), as in step 6 |
| Errors | 404 UNKNOWN_LINE, UNKNOWN_STOP; 400 INVALID_PARAMETER with the name, INVALID_PERIOD |

## 2026-12-21 – Step 8: web page
- **Static files in `src/main/resources/static`, plain JavaScript, served by Spring Boot.**
  Rejected: a framework, npm or a build step. Reason: three views do not need them, and the
  page must run from the same JAR without internet. The page is a client of the API only.
  (four tabs since step 11, with the delay map at `#map`; the reasons hold)
- **Chart.js 4.6.3 (the latest 4.x, MIT) is a local copy in `static/vendor`, with its license.**
  The file is taken unchanged from the npm package, whose hash was checked against the registry.
- **One period for all three tabs, above the tabs.** Rejected: a period in each tab. Reason:
  one filter above everything it applies to; switching tabs then compares the same days.
  (all four tabs since step 11)
- **The page sends only what the user has chosen and then shows what the API used.** Empty date
  fields and an untouched day type are left out; the answer fills them in. Reason: the defaults
  (28 days, today's day type) stay in one place, the API.
- **An hour with NOT_ENOUGH_DATA is null in the chart, so the line has a gap.** Chart.js leaves
  null points out of its tooltip, so a small plugin of ours picks the hour under the pointer and
  the page shows its own tooltip with both day types and their counts.
- **Every chart has a table: the line chart under "Show as a table", the ranking below the chart.**
  Reason: a value must not be readable only by hovering, which a phone cannot do.
- **The ranking shows the deviation without a sign ("1:15 мин"); everything else is signed
  ("+1:54 мин").** Reason: the ranking is the median of the absolute delay.
- **"90%" is written in the dictionaries; a test compares it with
  `latemeter.analysis.percentile`.** Rejected: a new API field for it. Reason: the static page
  cannot read the configuration, and the label is needed before the first answer.
- **i18n.js keeps one `"key": "value"` per line; `PageTranslationsTest` reads it as text.**
  Rejected: running the file in a JavaScript engine. Reason: Java 21 has none built in, and a
  dependency only for this test is not worth it. The test fails on any line it cannot read.
- **The two series use slots 1 and 2 of a colour-blind-checked palette, by day type, not by
  position; the dark theme follows the system.**
- **The tab is in the address (`#line`, `#stop`, `#ranking`).** Reason: a reload or a link keeps it.
  (`#map` added in step 11; `#stop/{id}` with the line in "An easier choice of the stop")

Check on the running application (port 8081) in headless Edge, with the data of 19–21 December:

| Question | Result |
|---|---|
| Page and its files | 200; the served files are the same as the sources |
| Stop 1806, weekend | 169 trips, 81 with an estimate; trolleybus 5 at 13:03: 13:04:54, +1:54 мин, as in step 7 |
| Bus 604 by hour | weekend 12–22 drawn; weekday only 9 (one point); hour 5 tooltip: both "not enough data (0)" |
| Language | EN remembered after a reload; `lang` and the title change too |
| Errors | INVALID_PERIOD and an offline network translated in both languages |
| Phone (375 px) | no horizontal scrolling of the page; all three tabs visible |

## 2026-12-21 – Step 9: recording for the demo
- **The demo replays a recording through the real collection; it is not a copy of collected
  arrivals.** Reason: the demo then shows the whole program working, Adapter included.
- **Recording is a flag of the normal application, `latemeter.record.enabled` (default false).**
  With it, each round downloads once and the same download is used for the collection and the
  recording; the recording comes after the arrivals are stored, so a full disk cannot cost an
  arrival. Rejected: a separate record profile and process. Reason: two processes would download
  the same data twice. The reduced timetable is still downloaded separately, once a day.
- **The recording may stop and start at any time.** The laptop sleeps, so there are no fixed
  dates. A new gzip file every hour and at every start (never overwritten), and every line is
  flushed: a killed process loses no written line, and Ctrl+C closes the file properly
  (checked with a real Ctrl+C). Rejected: one file per day. Reason: one crash would spoil it.
- **Only the tracked lines are recorded, as JSON lines.** Rejected: the raw protobuf. Reason:
  it holds the whole network (about 4 times more vehicles) and cannot be read by eye.
- **A reduced timetable is saved with the recording: gtfs-<day>.zip, only the rows of the
  tracked lines.** A new one is downloaded once a day after 04:00 (ЦГМ publishes at about
  03:30); a failed download is retried after 5 minutes and the saved one stays in use.
- **A recording that was never closed is read as bytes, not with a Reader.** A Reader asks
  for more data before returning a line, and the missing gzip ending then throws away every
  line already read (found by a test).
- **The demo clock is fixed at the last recorded snapshot.** Rejected: the first snapshot.
  Reason: a recording that starts on the evening before would make "today" the wrong day and
  the default period would leave out the recorded day.

## 2026-12-21 – Step 9: demo mode
- **The demo replays the whole recording at startup, as fast as possible.** Rejected: an
  accelerated replay "live". Reason: the page has no live view, and the charts need the whole
  day anyway. The replay starts on ApplicationReadyEvent, which comes after the import.
- **RecordedFeed is the second Adapter: Adaptee `RecordingReader`, Target `RealtimeFeed`.** The
  demo uses the normal `ArrivalCollector` and `ArrivalDetector`; only the beans of the clock,
  the timetable source and the feed are replaced (`@Profile("demo")` / `"!demo"`).
- **The replay commits once per hour of downloads (240), not per arrival.** Reason: a commit per
  arrival took about 38 ms per download, about 3 minutes per recorded day; with one transaction
  per hour it is about 11 ms. Live collection still commits every arrival.
- **Every start replays everything again; duplicates are skipped.** Rejected: skipping the replay
  when the schema has data. Reason: an interrupted start would then stay incomplete.
- **The demo refuses to start with latemeter.record.enabled=true.** Reason: it would record its
  own replay.
- **The newest gtfs-*.zip of the recording is imported, and the daily import is off (`-`).**

Check with the recording of Monday 12:38–13:01 (`--latemeter.demo.recording=file:recordings/`),
port 8081, while the collector was still writing the last file:

| Question | Result |
|---|---|
| Unclosed file | read to its last whole line, with a warning |
| Replay | 91 downloads, 1047 arrivals, 0 unknown trips, 1.0 s; a second start stored only the 28 new ones |
| Default period of the API | 2026-11-24 to 2026-12-21: ends on the recorded day |
| Stop 1806 | 270 trips, 6 already with an estimate after 25 minutes of data |

Check of the recording on Monday 12:01–12:35, port 8081 and a temporary schema, next to the running collector:

| Question | Result |
|---|---|
| Without the flag | import and collection as before; no recordings folder |
| With the flag, 5 minutes | 1702 vehicle positions collected and the same 1702 recorded; 202 arrivals stored |
| Reduced timetable | 1.1 MB (9.6 MB unpacked), 10 route ids: the nine lines and the empty trolleybus 6 |
| Size of the recording | about 0.6 KB per download (11 KB unpacked), about 90 vehicles; a whole day about 3 MB |
| Ctrl+C | the gzip file is complete (`gzip -t`) |

## 2026-12-21 – Step 10: estimate by trip, a trip day by day
- **A row of the realistic timetable is estimated from its own trip: line + stop + scheduled
  clock time + day type, one arrival per service date, all days of the period.** With fewer than
  3 days, from the hour as before (line, stop, scheduled hour, day type); with fewer than 3 there
  too, NOT_ENOUGH_DATA. The answer says which: `basis` TRIP or HOUR. This changes the rule of
  step 6 ("by line, stop, hour and day type"). Rejected: the GTFS trip_id. Reason: ЦГМ gives a
  trip a new trip_id with every timetable (step 4), so its history would start again.
  (the fallback to the hour replaced on 2026-12-21 – see "Realistic timetable: by trip only")
- **The key uses the clock time, as the hour group uses the clock hour: 25:10 is 01:10.** Checked
  in the database: no line, stop and day type has both 01:10 and 25:10. So the API keeps clock
  times, also in the `time` parameter of the history.
- **Two vehicles with the same key on the same day: the first arrival counts.** Tram 22 runs a
  short and a full trip together, at the same stops at the same minutes (345 of 78,585 keys; 5
  such pairs observed on 21 December, about a minute apart). Rejected: counting both. Reason: one
  day would count twice. The same rule as for a duplicate observation.
- **`GET /api/stops/{id}/lines/{type}/{number}/history?time=HH:MM:SS`: one trip day by day.**
  Same dayType, mode and period as the timetable; the estimate of the trip only, without the
  fallback to the hour. `time` is strict "HH:MM:SS", 00:00:00–23:59:59, as the API writes it.
- **The page opens a trip under its row: a bar per day (early below zero) and a dashed line of
  the estimate by the chosen mode,** the same number as in the row. One bar colour (slot 1): the
  sign is shown by the position against zero, not by colour. A table under "Show as a table".
- **The demo imports the services of the recorded days (from the day before the first one to the
  last one), not "today + 7 days".** Reason: a recording that ends on 27 December, with holiday
  services until the 30th, would otherwise leave out the weekday trips of 21–23 December, and
  their positions would be "unknown trips". The day before: a trip seen at 00:30 may belong to the
  previous service day. The normal import is unchanged. Checked: the saved GTFS still lists the
  past dates of December, so the window finds them.
- **The demo data in the repository may be up to about 25 MB** (was about 5 MB): several days are
  needed for 3 arrivals of the same trip.

Check on port 8081 in a temporary schema (dropped afterwards), with the recording of 21 December
and two synthetic copies moved to 22 and 23 December (only to see the TRIP path; never used as
demo data):

| Question | Result |
|---|---|
| Replay | 2418 downloads, 26,259 arrivals, 0 unknown trips |
| Stop 1806, weekday | 270 trips: 54 by trip, 35 by hour, 181 not enough data |
| History of trolleybus 5 at 12:36 | 3 days, median +6:18, the same as the row |
| Errors | 404 UNKNOWN_LINE, UNKNOWN_STOP; 400 INVALID_PARAMETER `time`, INVALID_PERIOD |
| Page (headless Edge) | the trip opens under its row, BG and EN, percentile reloads it, 375 px without page scroll |

## 2026-12-21 – Step 11: heat map of a line
- **The heat map is an addition to the project proposal.** It shows history, not live positions:
  the proposal leaves "a live map" out of scope, and this map does not show where the vehicles
  are now. It uses the same arrivals as the other use cases.
- **Metric: the added delay of a segment = the delay at stop N minus the delay at the previous
  stop of the same trip on the same day.** Median by segment, scheduled hour of arrival at stop N
  and day type, at least 3, otherwise NOT_ENOUGH_DATA. Rejected: the delay at each stop. Reason:
  it carries everything lost before that stop, so it cannot show where the time was lost.
- **Only neighbouring stops count; a trip that skipped a stop does not count for the two
  segments next to it.** Rejected: giving the time since the last seen stop to every segment in
  between. Reason: it cannot be split between them. In the data of 19–21 December 99.1% of the
  pairs are neighbours (26,757 of 27,017).
  (partly replaced on 2026-12-23 – see "Heat map: one segment across a stop that is never
  measured")
- **A segment is the pair of stop ids, so every trip of the line that passes the two stops counts:**
  shorter trips and trips no longer in the timetable too. Rejected: the trip_id or the route variant.
  Reason: a new timetable gives the trips new ids (step 4), as in step 10.
- **No direction_id: the direction comes from the route variants (the ordered stops of a trip).**
  The first direction is the most frequent variant of the active trips of the line and day type,
  the second the most frequent one that ends at another stop; a loop line has one. A tie goes to
  the variant of the trip with the lowest id, so the result never changes by chance. Rejected: a
  V2 migration with trips.direction_id. Reason: it changes the schema for something the data
  already shows; on all nine lines and both day types the rule finds the two full directions.
  The page keeps the chosen direction by its last stop, because the most frequent one can differ
  between weekdays and weekends (tram 11, trolleybus 7).
- **`GET /api/lines/{type}/{number}/segments` returns both directions with all 24 hours.** Same
  dayType and period as the other requests. Reason: the hour slider and the direction switch then
  need no new request (about 100 KB, 0.2 s for tram 20).
- **The map is drawn with straight lines between the stops' coordinates.** Rejected: shapes.txt.
  Reason: it is not imported (the reduced demo timetable leaves it out); straight segments are
  enough to see where time is lost.
- **Leaflet 1.9.4 (the latest stable, BSD-2-Clause) is a local copy in `static/vendor`, with its
  license, as Chart.js.** Taken unchanged from the npm package, whose sha512 was checked against the
  registry. Rejected: Leaflet 2.0, still a beta. Only its images for markers and the layer switcher
  are left out; the page uses neither.
- **The streets are OpenStreetMap tiles with "© OpenStreetMap contributors", the only thing the
  page loads from the internet.** Without internet the tiles fail quietly and the segments and
  stops are still drawn (checked with the tile server blocked).
- **Four colour steps with fixed limits, not a smooth scale:** ≤ 0 s green, 1–30 s yellow, 31–60 s
  orange, > 60 s red; grey and dashed for NOT_ENOUGH_DATA. The four colours are the status palette
  of the dataviz guide, the same in both themes. The line also gets wider with each step, so the
  order does not depend on colour alone. Reason: the limits are above the ~15 s precision of an
  arrival and split the medians of 19–21 December at about 50%, 75% and 95%.
  (replaced on 2026-12-21 – see "Heat map: new colour limits, blue for catching up")

Check on port 8081 in a temporary schema (dropped afterwards), demo mode with the recording of
21 December, next to the running collector:

| Question | Result |
|---|---|
| Directions, all nine lines | two full directions for both day types, ending at different terminals |
| Tram 20, weekday | 2 × 28 segments; 130 and 116 of 672 hour cells with an estimate after one day |
| Bus 604 at 15:00 | 22 of 24 segments coloured; the first one grey, as the first stop is never measured |
| Errors | 404 UNKNOWN_LINE; 400 INVALID_PARAMETER `dayType`, `to`; INVALID_PERIOD |
| Page (headless Edge) | tooltip = table row; tram 11 keeps its direction on the weekend; BG and EN; no script errors |
| Without tiles; 375 px | route and stops drawn; no page scroll, four tabs visible, the segment table scrolls in its box |

## 2026-12-21 – The browser always gets the current page

- **The static files are sent without `Last-Modified` and with `Cache-Control: no-cache`**
  (`spring.web.resources.cache.use-last-modified: false`, `cachecontrol.no-cache: true`). The jar
  gives all its files the same date, 1 February 1980. With that date and no Cache-Control, the
  browser kept the step 10 page after the update to step 11, and even a reload got 304 Not Modified.
  Now the browser asks for every file each time and gets the current one. Rejected: versioned file
  names (`app.js?v=…` or a content hash), which need a build step or a template, and a cache time,
  which still shows an old page for that long. Reason: the page is about 200 KB served locally, so
  loading it each time costs nothing noticeable.
- **`StaticFilesCachingTest` starts only the web part with the real application.yml, without a
  database.** It fails with the old settings (checked).
## 2026-12-21 – Grey street map by default

- **The street tiles are grey by default, with a "Grey map / Colour map" switch above the map.**
  OpenStreetMap draws motorways pink-red, main roads orange and secondary roads yellow, the same
  colours as the delay steps, so roads outside the city looked late. Grey is a CSS filter on the
  tile pane only (`grayscale(1)`, a little lighter in the light theme and darker in the dark one),
  so the segments, the stops and the "© OpenStreetMap contributors" line keep their colours. The
  choice is remembered in the browser (localStorage, as the language; without it the page just
  forgets). Rejected: another tile style (e.g. a grey basemap from another provider), which would
  be one more outside service with its own license and terms; and changing the delay colours,
  which are the validated status palette. Checked in both themes, at 375 px, in BG and EN.
## 2026-12-21 – Heat map: new colour limits, blue for catching up

- **Limits changed to 15 / 45 / 90 s, with a fifth colour, blue, below −30 s:** blue < −30, green
  −30 to +15, yellow +16 to +45, orange +46 to +90, red > +90 (whole seconds, as the API sends them).
  This replaces the four steps of step 11 (≤ 0 / 1–30 / 31–60 / > 60). Reason: with the old limits
  only about a third of the map was green, so it looked late everywhere. Measured on the collected
  data (8080, read only): 6,734 segment-hour cells with an estimate, all nine lines, both directions
  and day types, 24 Nov – 21 Dec (in practice a few days; half of the cells have 4 or fewer
  observations). The medians: p50 +10 s, p75 +30 s, p95 +63 s, p99 +105 s.

  | Limits (s) | blue < −30 | green | yellow | orange | red |
  |---|---|---|---|---|---|
  | 0 / 30 / 60 (step 11, no blue) | – | 43.0% | 37.6% | 14.1% | 5.3% |
  | 0 / 30 / 60 + blue | 6.5% | 36.5% | 37.6% | 14.1% | 5.3% |
  | **15 / 45 / 90 + blue (chosen)** | 6.5% | 58.2% | 25.0% | 8.9% | 1.4% (95 cells) |
  | 30 / 60 / 90 + blue | 6.5% | 74.1% | 14.1% | 3.9% | 1.4% |
  | 30 / 60 / 120 + blue | 6.5% | 74.1% | 14.1% | 4.7% | 0.6% (42 cells) |

  Why 15 / 45 / 90: green becomes the majority, and red keeps the segments that lose more than a
  minute and a half, such as tram 11 bul. Vardar → ul. Osvobozhdenie (1:00 by timetable, +1:15 to
  +1:35 in 8 different hours). 15 s is about the precision of an arrival. Rejected: 30 / 60 / 120,
  which makes three quarters of the map green and leaves red to 42 cells (tram 11 above would be
  orange); 30 / 60 / 90, equally green.
- **Blue `#1b64be` (step 550 of the palette's blue ramp) marks catching up: the median added delay
  is under −30 s.** OKLab ΔE against the green, normal vision 33.5 and with simulated protanopia /
  deuteranopia / tritanopia 31.9 / 31.4 / 13.6 (target ≥ 8; computed with the Machado matrices,
  as the palette validator needs Node); contrast 5.8:1 on white and 3.0:1 on the dark surface. The
  width of blue and green is the same, as neither loses time; the hue tells them apart.
- **The tooltip also shows the swatch and the words of the step** ("under −0:30 min – catching up"),
  the table its swatch, the legend all six.
- **Too little data is dark grey `#4d4d4d`, dashed, on a light casing, in both themes.** The old
  `#8c8c8c` had a contrast of 1.6:1 on the dark grey map. The light casing keeps the dashes visible
  on any background, also on the black page without internet.
- **`HeatMapLegendTest`** fixes the agreed limits and checks that the legend, the styles and both
  languages name the limits that app.js draws. It fails when one limit in app.js is changed alone
  (checked).

## 2026-12-21 – Realistic timetable: by trip only
- **The fallback to the hour is removed: a trip is estimated only from its own arrivals at the
  stop** (line + stop + scheduled clock time + day type, one arrival per day), and the field `basis`
  (TRIP/HOUR) is gone from the API. This replaces the fallback of step 10. Reasons: a row is read as
  "when does *this* trip come", but the hour value came from other trips, which can differ by
  minutes within one hour (at stop 1806, in the check below: trolleybus 5 at 12:36 +6:18, at 12:46
  +4:41, at 12:56 +1:21). On the collected data (8080, one weekday so far) the old version showed
  156 rows of stop 1806 "by hour" and none by trip, so every value on the page was borrowed from
  other trips. One basis is also simpler to explain, and the row and its chart now always show the
  same number. Rejected: keeping the hour as a fallback; a fallback to the neighbouring trips.
- **1–2 days give a value with the status `FEW_DATA`; 3 days or more `OK`; no day
  `NOT_ENOUGH_DATA`.** The page shows `FEW_DATA` in grey with a "few data" tag, and
  `NOT_ENOUGH_DATA` as "no data". Rejected: hiding the value under 3 days, which would leave most of
  the timetable empty for weeks; leaving the decision to the page by the number of days, which
  would put the limit 3 in JavaScript too. `FEW_DATA` is a new value of the shared `EstimateStatus`,
  but only the realistic timetable and the trip history give it (`DelayEstimate.allowingFew`); the
  other use cases still have no value under 3 (`DelayEstimate.of`). The history of a trip follows
  its row: with 1–2 days it also has `FEW_DATA` and the dashed line.
- **The page shows the expected time without seconds, as the minute a clock shows when the vehicle
  comes (12:37:40 → 12:37), and the exact delay ("+1:20 мин") and the number of days next to it.**
  Rejected: rounding to the nearest minute, which would show 12:38 when the vehicle is there at
  12:37:40, a time the passenger's clock has not reached yet. The API still gives the expected time
  to the second. All 78,931 scheduled times of ЦГМ are whole minutes, so the scheduled time loses
  nothing without its ":00".

Check on port 8081 in a temporary schema (dropped afterwards), demo mode with the recording of
21 December, a synthetic copy moved to 22 December and one of 15:00–19:00 moved to 23 December (only
to get rows with 2 and 3 days; never used as demo data), next to the running collector:

| Question | Result |
|---|---|
| Replay | 4523 downloads, 49,669 arrivals, 0 unknown trips |
| Stop 1806, weekday | 270 trips: 62 OK (3 days), 58 FEW_DATA (2 days), 150 no data; no `basis` field |
| Only 21 December | 120 FEW_DATA with 1 day, 150 no data |
| History of trolleybus 5 | 12:36: FEW_DATA, 2 days, +6:18 as the row; 14:56: OK, 3 days, +8:41 |
| Page (headless Edge) | grey values with the tag, "no data", 14:56 → 15:04 (+8:41); BG and EN, cautious mode; 375 px without page scroll |

## 2026-12-21 – Trips and days next to the observations; shorter explanations on the page
- **The line statistics, the ranking and the heat map also give `trips` and `days` for every
  value:** a trip is one run, a trip_id on one service date; a day is a service date. Reason: one
  late trip gives an observation at each of its stops, so the observations are not independent.
  Bus 305 at 18:00 on weekdays had 192 observations, but they came from 13 trips on one day (the
  check of 21 December), which is much less than "192" suggests. Rejected: counting trips by
  their scheduled time, as in the realistic timetable, which would count the same trip on
  five days as one; and changing the minimum, which stays 3 observations, as agreed.
- **The counts are a `Coverage` next to the `DelayEstimate`, not part of it.** The estimate is
  computed from delays only, and the realistic timetable needs no coverage (there every
  observation is one day of one trip).
- **The page writes "192 observations · 13 trips · 1 day"; the trips are left out when they equal
  the observations.** On the heat map a trip gives one added delay per segment, so the two numbers
  are always the same there and only the days are shown (also as a column of its table). The
  ranking table has the columns Observations, Trips and Days.
- **Each of the four tabs explains in one or two sentences what its number is,** for someone who
  sees the page for the first time: the line by hour counts every stop; the realistic timetable is
  the trip's own arrivals; the ranking is one number for the whole period and all hours, so it is
  smaller than the worst hour; the map compares the same trip on the same day, not the delay built
  up so far. The detail about skipped stops left the map text; it stays in this file and the README.

Check on port 8081 in a temporary schema (dropped afterwards), demo mode with the recording of
21 December only, next to the running collector:

| Question | Result |
|---|---|
| Bus 305, weekday, 18:00 | +25:34, 192 observations, 13 trips, 1 day; the same as the check in the database |
| Ranking | bus 305 last: 10:33, 1410 observations, 66 trips, 1 day |
| Heat map | trips = observations in every cell of bus 305 |
| Page (headless Edge) | texts in BG and EN, the counts in the table and the tooltip; 375 px without page scroll; no script errors |

## 2026-12-21 – An easier choice of the stop in the realistic timetable
- **Three ways lead to the same table:** the search, line → direction → stop along the route,
  and a click on a stop of the delay map. Choosing by line, or on the map, sets the line filter
  on that line; the search shows all lines. Reason: a passenger often knows the line, not the
  code or the exact name of the stop.
- **A line filter above the table: "All" and one button per line of the stop,** hidden at a stop
  of one line. The summary counts the rows shown. A line that does not stop there (an old link)
  falls back to "All".
- **The directions come from a new endpoint, `GET /api/lines/{type}/{number}/directions`,** the
  same routes as the heat map (`SegmentDelayService.routes`, one code path), but with the stops
  only. Rejected: reusing `/segments`, which also computes 24 hours of added delays for every
  segment and needs a period, only to list stops.
- **The choice is in the address: `#stop/204?line=TROLLEYBUS-6`,** plus `dayType` and `mode` only
  when chosen, so F5 and a shared link show the same table. The internal stop id, as agreed for
  the search. `history.replaceState`, not `pushState`: the address follows the page without
  filling the Back button with every click, as with the tabs. Rejected: a query string before the
  `#`, which would reach the server and need a change there for a static page.
- **The map click has a keyboard alternative:** the route picker does the same with ordinary
  select boxes. A larger invisible circle over each stop makes it easy to tap on a phone.

Check on port 8081 in a temporary schema (dropped afterwards), demo mode with the recording of
21 December only, next to the running collector, in headless Edge:

| Question | Result |
|---|---|
| `/directions` | all 9 lines have two directions; an unknown line 404, a wrong `dayType` 400 |
| Stop 1806, filter "Trolleybus 6" | 85 of 270 rows, address `#stop/204?line=TROLLEYBUS-6`, picker on direction "ПК Спартак → Люлин-3", stop 5 |
| F5 | the same filter, picker and rows |
| Route picker: tram 20, second direction, stop 5 | stop 0026, filter "Tram 20" |
| Map: trolleybus 5, weekend, 6th stop | stop 2327, `?line=TROLLEYBUS-5&dayType=WEEKEND`, same direction in the picker |
| Link with a line not at the stop; unknown stop | "All" and the address without the line; "No such stop." |
| BG and EN, 375 px | no page scroll, no script errors |

## 2026-12-23 – Heat map: one segment across a stop that is never measured
- **The problem:** НДК (1139) on trolleybuses 5 and 7 had no arrival at all, so both its segments
  were grey on every hour, while their neighbours had colour. The feed does not skip the stop:
  in the recording of 21 December all 81 trips report 1139, but then send no new position for
  100 s (median; up to 155 s), mostly staying in the feed with an old timestamp. At the other
  stops of the two lines the silence is 15–20 s. The 60 s limit of step 5 rejects every such
  change. In the database it was the only stop of the tracked lines with 0% measured arrivals.
- **Changes "neighbours only":** when a stop has no arrival of the line (the day type) in the
  whole period and both its neighbours along the route have some, the map shows one segment
  between the two neighbours. The added delay is the delay at the second minus the delay at the
  first, same trip and same day; both ends are real arrivals. The API names the stop in between
  as `viaStopId` (`null` for neighbours); the page draws the segment through it and says "via
  <stop> – not measured there" in the tooltip and the table. A general rule, no stop in the code.
- **Limits of the rule:** never across two stops in a row, and never across the first or the
  last stop (never measured, so the first and the last segment stay grey). A stop measured on
  some days is not crossed: on a day it was missed the time cannot be given to one segment, as
  before.
- **Rejected:** a longer limit than 60 s, or the first new position as the moment of arrival —
  the arrival can be anywhere in a window of up to 155 s, so the "about 15 seconds" in the README
  would no longer be true and the delay would be biased late; placing the arrival by the
  timetable or by distance, which invents it. The realistic timetable of such a stop stays "no
  data" (README, limitations).
- **The page explains the grey segments** under the legend: the first and the last segment are
  always grey, and a stop without positions for over a minute is crossed (example: НДК).

Check on port 8081 in a temporary schema (dropped afterwards), demo mode with the recording of
21 December only, next to the running collector, in headless Edge:

| Question | Result |
|---|---|
| Segments across a stop, all 9 lines, both day types | only 0363 → (1139) → 1806 on trolleybus 5 (44 observations) and 0363 → (1139) → 0399 on trolleybus 7 (36) |
| Trolleybus 5, weekday, by hour | OK at 12:00 and 14:00–20:00, from −0:45 to +0:25; 13:00 and 21:00 have 1 observation |
| First and last segment of every direction | still grey, 0 observations |
| Page, 15:00 | row 9 "БУЛ. ПРАГА → УЛ. 6-ТИ СЕПТЕМВРИ / via … – not measured there", −0:25, 5 observations, 1 day; the tooltip says the same; 20 of 22 segments coloured |
| BG and EN, 375 px | legend and text under it in both languages; no page scroll, no script errors |

## 2026-12-23 – Import: services of the next 30 days with at least 5 dates
- **Was "services that run in the next 7 days with more than one date"; now the next 30 days and
  at least 5 dates.** Two problems over the holidays, both seen in the saved GTFS of 21–23 December:
  - **A special weekday timetable among the regular one.** Bus 280 has a service of its own for
    29–31 December, `16686308461` (156 trips, 3 dates, a copy of the weekend timetable). Its three
    dates are weekdays, so it became WEEKDAY, and from the import of 23 December (29 December is in
    the window) its trips stood between the regular ones in the realistic timetable: at stop 0494
    towards Студентски град 78 rows "no data" (12:10, 12:22, 12:34 …) between rows with 3 days.
    The same for 305, 604 and trams 11, 20, 22: 766 trips, about 17,600 rows. Trolleybuses have no
    such service: their regular weekday one also runs on 29–31 December.
  - **The regular weekday trips would be deactivated.** The weekday services of the buses and trams
    run on 21–23 December and next on 4 January. The import of 24 December (window 24–30) would
    find none of their dates and set their trips inactive until 29 December.
- **Why 5 dates:** the special services of the tracked lines have 1–3 dates (1 January; 29–31
  December for buses, 29–30 for trams; 31 December), the regular ones 38–331. **Why 30 days:** the
  longest break of a regular service around the holidays is 24 December–3 January (11 days); 30
  days also cover a longer break, such as a school holiday.
- **Checked with the real selector on the three saved GTFS files:**

  | Import day (file) | Old rule | New rule |
  |---|---|---|
  | 21 Dec (gtfs-2026-12-21) | 3119 trips | 3119 trips, the same services |
  | 22 Dec (gtfs-2026-12-22) | 3119 | 3119, the same |
  | 23 Dec (gtfs-2026-12-23) | 3885: + the 6 services of 29–31 Dec | 3119 |
  | 24 Dec (gtfs-2026-12-23) | 2472: without the 6 regular weekday services of buses and trams | 3119 |
  | 27 Dec (gtfs-2026-12-23) | 2472 | 3119 |

  On every day the new rule picks exactly one weekday and one weekend service per line, the same
  18 services.
- **A trip that comes back is active again:** the import writes every trip it selects with
  `active = true`, under the same key (a test for the import and the repository contract).
- **Limitation:** on days with a special timetable the vehicles run trips that are not imported;
  they are "unknown trips" and their arrivals are not recorded (README). Before: only 31 December
  and 1 January.
- **Cost:** a new regular timetable is imported up to 30 days before it starts, so for up to 30
  days the old and the new one stand side by side. Example in the feed: bus 305 has a new weekday
  service from 24 March 2027 (`8933945781`) and the current one ends on 23 March: from 23 February
  the realistic timetable of 305 would show both. Rejected: a shorter window (loses the regular trips
  over a break) and choosing one service per line and day type (the GTFS does not say which one
  replaces which). To be looked at again before such a change, if the project is still running.

## 2026-12-23 – Realistic timetable: why a trip has no data
- **A row without any day says why, when the data can tell; otherwise "no data" as before.**
  In the weekday data of 21–23 December, apart from the holiday trips, 4261 rows of trips that
  were measured elsewhere had no day: 3980 at the first or last stop, 191 at a stop without
  positions (НДК 1139: 99 rows of trolleybus 5, 86 of trolleybus 7), 88 at the second stop near
  the terminal (Люлин-3 0651/0652, the trip appears in the feed after it), 2 others. "No data"
  alone looked like a fault of the program.
- **The API gives a code, `noData`, the page the sentence (BG/EN):** `FIRST_STOP` "starts here –
  not measured"; `LAST_STOP` "last stop of the trip – not measured"; `STOP_NOT_MEASURED` "not
  measured here – vehicles send no position"; `MEASURED_ELSEWHERE` "measured at other stops, but
  not here". Only for a row with 0 days; null otherwise.
- **The rules, in this order:** first stop of the trip; last stop; no trip of the line (the day
  type) has an arrival at this stop in the period, while this trip has arrivals at the stops just
  before and after → `STOP_NOT_MEASURED` (the same idea as the heat map's crossing); the trip has
  arrivals at any other stop → `MEASURED_ELSEWHERE`. The neighbours keep the second stop of a
  route out of `STOP_NOT_MEASURED`: its previous stop, the first, is never measured.
- **Only the stop times and arrivals of the rows without data are read** (`findByTrips` on the
  observations, a new repository method in the contract), not the whole line: a few dozen trips.
- **No schema change.** Rejected for now: "does not run in the period" and "not seen in the ЦГМ
  data" — they need the service dates in the database (a new migration). The holiday trips that
  caused most empty rows are no longer imported (the entry above).

Check on port 8081 in a temporary schema (dropped afterwards), demo mode with the recording of
21–23 December (106,507 arrivals, 0 unknown trips), in headless Edge:

| Stop, weekday | Rows |
|---|---|
| НДК (1139) | 99 trolleybus 5 + 86 trolleybus 7, all "not measured here – vehicles send no position" |
| Люлин-3 (0651) | 73 "measured at other stops, but not here", 14 with 1–2 days |
| Люлин-3 – УХО (0610), terminal | 173 "starts here", 173 "last stop of the trip" |
| Невродиспансер (0494), bus 280 | 180 rows, all with days: the 78 holiday trips are gone |
| Page | BG and EN; at 375 px the sentence wraps in its column, no page scroll, no script errors |

## 2026-12-25 – The default day type comes from today's timetable
- **Without `dayType`, the API takes the type of the services that run today, not of the date.**
  WEEKEND when a weekend service of the tracked lines runs today, WEEKDAY when only weekday ones
  do; without any imported service on the date (before the first import, or a day of special
  timetables only, such as 1 January) the day of the week decides, as before. This replaces
  "dayType of today" of the API (step 7, CLAUDE.md). Reason: on Thursday 24 and Friday 25 December
  the vehicles ran the weekend timetable (all 26,260 and 11,572 arrivals of the two days were of
  weekend trips), but the page opened the weekday one in the realistic timetable, the delay map
  and the route picker. The page itself is unchanged: it shows the day type the API used.
- **The dates are kept in memory (`ServiceCalendar`), filled after every successful import from the
  dates of the imported services.** Rejected: a migration with the service dates, a schema change
  only for a default; and a list of public holidays in the code, because ЦГМ decides what runs on a
  holiday and the timetable already says it. A failed import keeps the dates of the last good one;
  if the import at startup fails, the day of the week decides until the next import.
- **The demo follows the same rule for the last recorded day,** because it imports the services of
  the recorded days (a test with a recording that ends on Friday 25 December).
- **Only the imported services count.** A special timetable with fewer than 5 dates is not imported
  and does not change the day type of its dates.

## 2026-12-25 – Clean-up after the review before the deployment step
- **The scheduler catches only a service exception.** `ArrivalCollector` turns the data layer's
  `RealtimeFeedException` into `FeedUnavailableException` (service), with the same message and
  cause, so `CollectionScheduler` imports nothing from data. Reason: a layer only uses the one
  below it.
- **The minimum of 3 observations is one constant, `DelayEstimate.MINIMUM_OBSERVATIONS`.** It was
  repeated in the four analysis services. The agreed rule is the same for all use cases, so it
  lives where the estimate is made.
- **An unknown path under `/api/` is `404 UNKNOWN_PATH`, our JSON as every other API error.** Spring
  sends such a path to the static files, which throw `NoResourceFoundException`; the handler answers
  it with our code only under `/api/`, and leaves Spring's 404 for a missing file of the page.
  Rejected: a catch-all `/api/**` controller method, which would also answer a wrong HTTP method of a
  known path with 404 instead of 405.
- **Removed code that only tests used:** `StopRepository.findByCode` (the tests use `findByIds` or the
  stop search), `RecordingService.hasTimetable()` and `SnapshotRecorder.currentFile()`.
- **An unclosed recording file is reported once.** The demo reads the last file three times (first
  and last download, replay), and the same warning came three times.

## 2026-12-25 – The realistic timetable on a narrow phone
- **Under 480 px the headsign is shown under the line and the delay under the expected time;
  their own columns are hidden.** Both are written twice in the page and CSS shows one of them, so
  the table stays one table and nothing changes above 480 px. Reason: at 375 px the expected time,
  the delay and the days were outside the screen, behind a horizontal scroll of the table. Hiding
  only the headsign was not enough: the table was still 516 px wide (BG) for 325 px of space.
- **Also under 480 px:** the column headings wrap ("По / разписание"), "few data" goes under the
  number of days, the cells have smaller side paddings, and the row button is 24 px wide (the
  minimum target of WCAG 2.2; the whole row opens the trip too). Rejected: a different layout for
  phones (cards instead of rows), which would duplicate the rendering code.
- **Checked in headless Edge at 375 px, BG and EN:** the table is exactly as wide as its box (325 px)
  at stop 1806 on a weekend and a weekday, in the cautious mode and with a trip opened, at НДК (1139)
  and at the terminal Люлин-3 – УХО (0610), where the rows give the reason for no data; at 481 px and
  1280 px the columns are as before; no page scroll, no script errors. Between 481 and 769 px (BG;
  EN up to about 690 px) the full table still scrolls inside its box, as before: it needs 688 px
  (BG) or 612 px (EN) of box at stop 1806.

## 2026-12-25 – LF line endings for every text file
- **`.gitattributes` starts with `* text=auto eol=lf`; only `*.cmd` stays CRLF.** Git stores
  every text file with LF and checks it out with LF on Windows too, whatever `core.autocrlf`
  says. Reason: with `core.autocrlf=true` four files had CRLF in the working copy, and the
  Dockerfile, shell scripts and Kubernetes files of the next step are run on Linux, where a CR
  breaks a script. `mvnw.cmd` keeps CRLF because cmd.exe needs it. Binary files (PDF, ZIP) are
  recognised by `text=auto`; `*.pb` stays marked binary, as before. `git add --renormalize .`
  changed no file in the repository: the index already had LF everywhere. Rejected: relying
  on each developer's `core.autocrlf`, which differs between machines.

## 2026-12-25 – Step 12: deployment (ВОТ), the settings it needs
- **One image, two Deployments: latemeter-web (2 replicas, RollingUpdate, no collection) and
  latemeter-collector (1 replica, Recreate).** Rejected: one Deployment of 1 collecting replica (a poor
  Rolling Update to show), 2 collecting replicas (each would download the positions every 15 seconds,
  rejected in step 9), leader election (much more code for the same result). Recreate stops the
  collection for about 40 seconds at a deploy (start and import); the rule "exactly one collector" is
  worth it. Two collectors at once would not store duplicates anyway (UNIQUE + ON CONFLICT DO NOTHING).
- **`latemeter.collection.enabled` (default true) turns the collection off; the scheduler then does
  nothing and says so once in the log.** A plain boolean in `CollectionScheduler`, not a conditional
  bean, so that a plain JUnit test checks it. A missing setting means on (`@DefaultValue("true")`):
  a boolean left out of a record would be false and silently stop the collection. Recording refuses to
  start without the collection, which writes it.
- **Every pod imports the timetable, at startup and at 04:30.** Reason: the default day type comes from
  `ServiceCalendar`, which only an import fills, in memory. Concurrent imports are safe: every write is
  an `ON CONFLICT DO UPDATE` in one transaction, so the second waits for the rows of the first and ends
  in the same state. Rejected: importing only in the collector (the web pods would take the day type
  from the day of the week, wrong on 24–25 December); an advisory lock around the import (not needed).
  Flyway is safe too: it holds a PostgreSQL advisory lock while migrating (`PostgreSQLAdvisoryLockTemplate`
  in flyway-database-postgresql 12.11.0), so pods that start together migrate once.
- **Actuator, only for the liveness and readiness probes.** In Spring Boot 4.2 the probes are on and only
  `health` is exposed by default (checked in the metadata of the 4.2.0 jars); application.yml writes
  the exposure anyway. Readiness is UP only after the import at startup (checked: 503 for 21 seconds,
  then UP), so a Rolling Update sends no request to a pod without its calendar. Rejected: a probe on
  `/api/lines`, which answers during the import.
- **The database host is `POSTGRES_HOST` (default localhost) in the JDBC URL; the port stays 5432.**
  Rejected: a `POSTGRES_PORT` variable. Reason: Kubernetes sets `POSTGRES_PORT=tcp://10.x.x.x:5432` in
  every pod for a Service named `postgres`.

## 2026-12-25 – Step 12: the Docker image and Docker Compose
- **The Dockerfile has two stages from the official `eclipse-temurin:21` images: the JDK and the Maven
  Wrapper build the JAR, only the JRE and the JAR go into the image.** The JAR is extracted in its
  four layers (`-Djarmode=tools extract --layers`, checked with the 4.2.0 JAR): a code change replaces
  only the last one, 389 kB, instead of the 28 MB of libraries. The dependencies are downloaded in a
  layer of their own, rebuilt only when pom.xml changes. The image is 457 MB, 407 MB of it the JRE.
  Rejected: a cache mount for `~/.m2` (lost in CI, where only layers are cached), and running the tests
  in the image build (CI runs them before; the build stage has no `src/test`).
- **The application runs as user `latemeter` (UID 10001); its files belong to root, read-only for it.**
  A UID number in `USER`, so that Kubernetes can check `runAsNonRoot`. The image does not need `TZ`:
  `main()` sets the zone. Recording in a container is not supported (the working directory is not
  writable); it is not needed there.
- **`.dockerignore` excludes everything (`*`) and lets in only `mvnw`, `pom.xml`, the wrapper's
  properties and `src/main/`.** Rejected: a list of what to leave out. Reason: a new file (a 26 MB
  collector JAR, a recording, a secret) would reach the build until someone remembers to list it.
- **`HEALTHCHECK` asks the readiness probe with curl** (present in the Temurin image), so
  `docker compose ps` shows "healthy" only after the import. Kubernetes ignores it and uses its probes.
- **`-XX:MaxRAMPercentage=75` in the ENTRYPOINT.** Without it the heap is a quarter of the container's
  limit. The application used about 460 MB in the container.
- **compose.yaml: `postgres` (official `postgres:17`) and `app` on the network `backend`; the app
  finds the database by the service name (`POSTGRES_HOST: postgres`) and starts after its healthcheck.**
  The volume keeps its name `latemeter-data`: the collected data is in `latemeter_latemeter-data`.
  `container_name` is removed and the host ports are `APP_PORT` and `POSTGRES_HOST_PORT`, so that a
  second copy runs with `-p latemeter-check` and other ports. The next `docker compose up` on the
  default project recreates the database container under the name `latemeter-postgres-1`, with the
  same volume. Rejected: two networks (frontend and backend), which add nothing while the database
  port is published for the tests. `DeploymentFilesTest` checks the volume, the password from `.env`,
  the network, the user and the `.dockerignore` rules.
- **Until the demo recording stops (27 December), only `docker compose up -d postgres`:** the
  recording collector holds port 8080. (No longer needed since 28 December: the recording stopped.)

## 2026-12-25 – Step 12: CI that tests, builds and publishes the image
- **CI runs the integration tests too (`./mvnw -B verify -Pit`), against a `postgres:17` container that
  the job starts with `docker run` and a random password (masked in the log).** This replaces "only
  locally" of step 3; the ВОТ criteria ask for unit and integration tests in the pipeline. Rejected: a
  service container with the password in a repository secret, because secrets are not given to pull
  requests from forks, so their runs would fail; and a fixed password in the workflow, a password in
  the code. The job waits with `pg_isready -h 127.0.0.1`: during its first start the image runs a
  temporary server on the socket only, which a socket check would take for the real one.
- **Two jobs: `build-test`, then `image` (`needs: build-test`), so no image is built from code that
  failed its tests.** Every run builds the image, which checks the Dockerfile in pull requests too; only
  a push to `main` logs in and pushes. Tags: the full commit SHA (unique, the one a deployment will use)
  and `latest`. Rejected: tags from docker/metadata-action, more than the two tags need.
- **GitHub Container Registry with the run's `GITHUB_TOKEN`; `packages: write` only in the `image`
  job, the workflow default is `contents: read`.** Rejected: Docker Hub, which needs an account and a
  token stored as a secret. The image is `ghcr.io/tues-pbl-2026-2027/11a_victor_marinchev`, named after
  the repository, not `latemeter`, so that it cannot clash with another student's package in the same
  organisation. The label `org.opencontainers.image.source` links the package to the repository.
- **The build layers are cached in the GitHub Actions cache (`type=gha`)**, so the dependency layer is
  reused until pom.xml changes.
- **`cancel-in-progress` only outside `main`:** a newer push makes an older branch run useless, but on
  `main` every commit is published (and later deployed).
- **The actions are at their current major versions** (checkout v7, setup-java v6, upload-artifact v7,
  docker/setup-buildx-action v4, login-action v4, build-push-action v7), checked on 25 December. The
  workflow passed actionlint 1.7.12 with shellcheck. `DeploymentFilesTest` checks that the image job
  needs the tests, pushes only from main with the SHA tag, and alone has `packages: write`.

## 2026-12-28 – Step 12: LateMeter on Kubernetes
- **Plain YAML in `k8s/`, put together by a kustomization (`kubectl apply -k k8s`), one file per
  component.** Rejected: a Helm chart, which adds templates and a tool for one environment. kustomize
  is part of kubectl; it also makes the Secret and sets the image tag, which CI will set to the SHA.
- **The password only in `k8s/secret.env` (ignored by Git), turned into the Secret `latemeter-db` by
  the kustomization's `secretGenerator`, without the hash suffix,** so that the name stays
  `latemeter-db`. Every `POSTGRES_PASSWORD` is a `secretKeyRef`; the ConfigMap `latemeter-config` has the
  rest (host, database, user). Rejected: a Secret manifest with base64 (base64 is not encryption) and
  `kubectl create secret` by hand only (CI could not do it the same way). Changing the password later
  needs a change in PostgreSQL too: the image sets it only when it creates the database.
- **The package in GHCR stays private: the organization does not allow public packages.** Both
  Deployments pull with `imagePullSecrets: ghcr-pull`, a docker-registry Secret made by hand once from a
  personal access token with only `read:packages`; it is not in the repository and not in the
  kustomization, so `kubectl apply -k` never overwrites it.
- **PostgreSQL is a StatefulSet of 1 with an explicit PersistentVolume (`hostPath` under
  `/var/lib/k8s-pvs`, where Docker Desktop keeps its own volumes, `storageClassName: manual`, `Retain`)
  and a claim bound to it by `volumeName`.** Rejected: the default `hostpath` StorageClass, which
  creates the PV by itself and deletes it with the claim; the criteria ask for a PV and a PVC that one
  can show. The `postgres` Service is ClusterIP: only the pods reach the database. The database's
  `TZ` comes from the ConfigMap key `POSTGRES_TZ`, given only to the database container, so the
  application still takes its zone from the code. Deleting `postgres-0` was tried: the new pod had the
  same data, and the applications reconnected by themselves (Hikari drops the dead connections).
- **The web pods: RollingUpdate with `maxSurge: 1, maxUnavailable: 0`, readiness on the Actuator, and a
  `preStop` sleep of 5 seconds,** so that the Service stops sending requests to a pod before it stops.
  Tried with `kubectl rollout restart`: 195 requests during the rollout, all 200. The NodePort is
  30080. The collector has no Service: nobody calls it.
- **Every application pod: an init container (`postgres:17`, `pg_isready`) waits for the database;
  `runAsNonRoot` with UID 10001, no privilege escalation, no capabilities; `enableServiceLinks: false`.**
  A startup probe on the liveness allows up to 2 minutes for the start; the import after it does not
  count, because liveness is UP during the import. Memory: request 512 Mi, limit 1 Gi (used 330–440 Mi
  after the import); the database 256 Mi / 512 Mi. The three pods that started together imported the
  timetable at the same time without an error, and Flyway migrated once.
- `DeploymentFilesTest` checks that every manifest is in the kustomization, that no Secret is in Git,
  that every password comes from `latemeter-db`, the pull secret, the image without a tag, the non-root
  user, the probes, two web replicas with `maxUnavailable: 0`, one collector with `Recreate`, the PV
  with `Retain` and the NodePort.

## 2026-12-28 – Step 12: deployment from CI
- **A third job, `deploy`, after `image`, only on a push to `main`, on a self-hosted runner with the
  labels `self-hosted, latemeter-k8s`, in the environment `k8s-local`.** The cluster is local, so a
  GitHub-hosted runner cannot reach it. Pull requests never get to the runner: the `if` of the job, the
  environment that accepts only `main`, and approval for workflows of outside contributors. Rejected:
  required reviewers on the environment (every deploy would wait for a click, the defence shows an
  automatic one), and exposing the cluster's API to the internet.
- **The steps are Windows PowerShell 5.1 (`shell: powershell`), one kubectl per step.** The runner
  stops a step at a cmdlet error but checks only the exit code of the last native command, so two
  kubectl calls in one step could hide a failure. Files are written with `[IO.File]::WriteAllText`
  (UTF-8 without a BOM; `Set-Content` of 5.1 writes ANSI). Tried by running the job's scripts as the
  runner does (`powershell -command ". 'script.ps1'"`, its first and last line, redirected output): a
  kubectl line on stderr with exit 0 does not fail a step, exit 1 does; an empty secret and a
  kustomization without `newTag: latest` stop it. Execution policy RemoteSigned lets the local script
  run.
- **The password: the environment's secret `K8S_DB_PASSWORD` → `k8s/secret.env` of the runner's
  checkout → the Secret `latemeter-db`; the file is deleted at the end even after a failure (and
  `actions/checkout` cleans ignored files on the next run).** It must be the password the database in
  the cluster was created with: PostgreSQL takes it only at the first start. The secret goes to the
  step through `env`, never written into the script (`DeploymentFilesTest` checks all jobs).
- **The image tag: the step replaces `newTag: latest` with the commit SHA in the runner's checkout
  only.** Rejected: committing the SHA back to the repository (a commit per deploy, and a loop of
  workflow runs), and `kubectl set image` after `apply` (two rollouts). Both Deployments then roll: the
  web pods one by one, the collector by Recreate.
- **`kubectl --context docker-desktop`** in every step, so that a deploy never goes to another cluster
  of the same kubeconfig.

## 2026-12-28 – Step 9: the demo data
- **The whole recording: Monday 21 December 12:38 to Monday 28 December 12:30, 182 files (10.9 MB),
  and only `gtfs-2026-12-28.zip` (1.1 MB); 12 MB in `src/main/resources/demo/`.** 22–27 December are
  full days (the longest pause 35 s, under the 60 s that loses an arrival); the 21st has a gap of 67
  minutes (13:16–14:23) and the 28th ends at 12:30. Rejected: "3 weekdays + 2 weekend days". Reason:
  by the timetable, 24–28 December all ran the weekend services, so the recording has only two full
  weekdays (22, 23) and the afternoon of the 21st; leaving out a day saves about 1.2 MB and costs days
  of data. Only the newest timetable is imported, so the other seven would be dead weight: its trips
  and stop times are the same as on 22 December, it still lists the past dates, and every recorded
  trip is in it.
- **What the demo shows:** "today" is 28 December, a weekend by the timetable, so the page opens on
  weekends: 99.7% of the realistic-timetable rows have 3–5 days. Weekdays: 48.5%, because the trips
  before about 12:30 have only 22 and 23 December (`FEW_DATA`), the afternoon and evening ones 3 days
  (about 93%). Rejected: recording another weekday (the first regular one is 4 January 2027), whose new
  timetable might give the trips new ids and lose the December positions. The README says so.
- **The demo data is not in the Docker image (`.dockerignore`).** The containers collect live; with it,
  every code change would send a 12 MB layer to GHCR and to each deployment. `DeploymentFilesTest`
  checks the rule; the JAR (41 MB) still has it, for `java -jar`.
- **`DemoRecordingTest` checks the data in the JAR:** at most 25 MB, one timetable, 182 files, the
  import window 20–28 December, "today" = 28 December with the weekend timetable.

Check with the README command (`--spring.profiles.active=demo --server.port=8081`, schema
`latemeter_demo` of the Compose database):

| Question | Result |
|---|---|
| First start | import 20 s, replay 154 s: 39,566 downloads, 228,947 arrivals, 0 unknown trips |
| Against the live collection | the same count on 22, 24, 26, 27 and 28 December; +64 on the 23rd, +4 on the 25th |
| Second start | 0 new arrivals (228,950 already stored), 132 s |
| Defaults | WEEKEND, 1–28 December, median |
| Stop 1806 (id 204) | weekend 169 trips OK; weekday 143 OK and 127 FEW_DATA |
| Ranking, heat map, history | 9 lines OK; tram 20 segments; trolleybus 5 at 10:04, five days |

## 2026-12-28 – Heat map limits checked on nine days
- **The limits stay 15 / 45 / 90 s (blue under −30).** Checked again on all collected data (19–28
  December, read only): 16,751 segment-hour cells with at least 3 arrivals (was 6,734), a median of 15
  arrivals per cell. Added delay = (actual at N − actual at N−1) − (scheduled at N − scheduled at N−1) of
  the same trip and day, neighbours only (without the segments across a stop that is never measured).
  The medians: p50 +2 s, p75 +20 s, p95 +52 s, p99 +80 s (were +10, +30, +63, +105).

  | Limits (s) | blue | green | yellow | orange | red |
  |---|---|---|---|---|---|
  | 0 / 30 / 60 | 8.0% | 41.5% | 37.3% | 10.2% | 3.1% (511 cells) |
  | **15 / 45 / 90 (kept)** | 8.0% | 64.9% | 20.7% | 5.9% | 0.6% (102) |
  | 15 / 60 / 120 | 8.0% | 64.9% | 24.1% | 2.8% | 0.3% (43) |
  | 30 / 60 / 90 | 8.0% | 78.8% | 10.2% | 2.4% | 0.6% |

  Weekdays alone: 62 / 23 / 6.6 / 1.0% (green / yellow / orange / red); weekends 68 / 18 / 5 / 0.2%;
  only cells with at least 10 arrivals: 65 / 21 / 6 / 0.6%. Reason to keep them: green is still the
  majority and red marks a few places that lose time every day (pl. Ruski pametnik → bul. Praga on
  trolleybuses 5 and 7, 7 hours each; tram 20 around ul. Oborishte; bus 604 to Orlov most). The lower
  medians come mostly from the lighter holiday traffic of 24–28 December; limits fitted to them would be
  too low for a normal week. 30 / 60 / x would make four fifths of the map green.

## 2026-12-28 – Step 13: clean-up of the code
- **Removed code that only tests used:** `StopTimeRepository.find` (with its SQL), `Coverage.NONE` and the
  shorter constructors of `ArrivalCollector`, `RealisticArrival` and `SegmentDelay`; the tests build the
  full form. `RecordingService.saveTimetableIfDue` is package-private. Reason: code that production never
  runs still has to be read and kept in step.
- **No empty catch block:** a temporary file that cannot be deleted is logged as a warning. It is still
  not thrown: from a `finally` it would hide the error that matters.
- **A broken line of a recording is bad input, not a bug:** `RecordedDownload` rejects a missing field with
  `IllegalArgumentException`, and `RecordingReader` no longer catches `NullPointerException`, which would
  also hide a real bug. A test covers the JSON `null`, `{}` and each missing field.
- **Named constants** for the seconds of an hour and a day in `ServiceTime` and for the GTFS route types.
- **`@EnableScheduling` and the settings are turned on in `ApplicationConfig`,** not in the import's
  configuration, because the collection uses them too.
- **Kept on purpose:** `Optional<RecordingService>` in `ArrivalCollector` (the recording is either on or
  off for the whole run; Spring gives an empty Optional when its bean is absent, and there is no null to
  check); `LineRankingService` and `ArrivalDetector` take the tracked lines as a plain collection, which
  their tests can build without Spring.

## 2026-12-28 – Step 13: simpler code, the same behaviour
- **The directions of a line are a class of their own, `LineRoutes`;** `SegmentDelayService` only measures
  the segments and gets the routes from it. Reason: the class had two jobs, and `/directions` needs only
  the routes. The rule of the directions is unchanged (see step 11).
- **Long methods split:** the measuring of the heat map (`TripStops`, `addSegmentEndingAt`) and the reason
  for a row without data (`reasonFor`); each part is now under 25 lines.
- **Repeated code in one place:** the trips of a group of observations (`ObservedTrips`, three analyses),
  the 0–23 series and the number of hours (`HourlyDelay.allHours`, `HOURS_PER_DAY`), the totals of the
  collection rounds (`CollectionTotals`, the live log and the demo) and the 404 of an unknown line
  (`PathParameters.line`, four endpoints). Rejected: a base class for the analyses, which would tie them
  together by inheritance for one shared method.
- The tests did not change except for building the new classes; they check that the behaviour is the same.

## 2026-12-28 – Step 13: tests of wrong input
- **Every check of a record has a test that it refuses the wrong value:** `LineKey`, `Stop`, `StopTime` in
  `ModelValidationTest`, `TrackedLines` and `HourlyDelay` in their own tests (also the 0–23 series).
- **`ScheduleSelectorTest` tests the rules of the import on a timetable built in memory** (a small
  `Schedule` of the test), not through a ZIP: tracked lines only, at least 5 dates, the window of today
  to 29 days ahead, the day type by most dates, trips without stop times, a missing stop, the demo's
  recorded days. Rejected: only `ScheduleImportServiceTest` with ZIP files, where every case needs a
  changed copy of the ZIP and the rule is tested through the import.

## 2026-12-28 – Step 13: the commit in the rollout history
- **The deploy job writes `kubernetes.io/change-cause: commit <SHA>` on both Deployments**, so
  `kubectl rollout history` names the commit of every revision, e.g. before a `rollout undo`. The value
  is in a kustomize patch of `k8s/kustomization.yaml` ("by hand, image latest" for a manual apply) and
  the job replaces it in its own checkout, as it does with `newTag`. The patch targets the Deployments'
  own metadata. Rejected: `commonAnnotations`, which also goes onto the pod templates (every deploy
  would restart the pods for nothing new) and onto the StatefulSet of the database; `kubectl annotate`
  after the apply, which annotates after the rollout has begun and is lost on the next apply.
- **`.github/actionlint.yaml` names the label `latemeter-k8s` of the self-hosted runner**, so actionlint
  checks the workflow without a false warning.

## 2026-12-28 – Step 13: the defence script; RBAC for the runner deferred
- **`docs/DEFENCE.md` is the script of the defence**, in English like the other documents: the checks
  before it, the live demo of the deployment step by step, the demo of the analyses and short answers.
  **The analyses are shown only with the demo profile** (the recorded week, the same on any day), and
  the cluster only for the deployment: 29 December to 1 January run special timetables, which are not
  measured, and the cluster has data only since 28 December. The settings are shown with `printenv`
  of named variables, `describe` and `get secret` without `-o yaml`, so the password never appears.
- **Deferred: a ServiceAccount with a Role only in the namespace `latemeter` for the runner.** The
  runner runs as the user whose kubeconfig is the cluster's admin, and any job can read that user's
  files, so a limited kubeconfig protects only with a separate Windows user for the runner. The
  Namespace and the PV are cluster-scoped and would need a ClusterRole limited by `resourceNames` or a
  one-time apply by an administrator. About 2–3 hours, and a broken deploy right before the defence
  would cost more than it gains; it is under "What I would improve" in `DEFENCE.md`.
