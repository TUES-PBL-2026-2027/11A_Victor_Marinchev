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
- **Arrival is not detected by distance if the feed provides
  current_stop_sequence (to be checked in step 5).** This replaces the distance
  fallback in the project proposal.
- **The service date is start_date from the feed, otherwise the closest date by
  timetable.**
- **Line statistics are grouped by scheduled hour (0–23).**
- **The realistic timetable groups by line, stop, hour and day type, and needs at
  least 3 observations.** It offers the median or the 90th percentile; the
  percentile is set in the configuration.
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
- **The import runs at startup and every day at 04:30.** Reason: ЦГМ publishes the
  timetable at about 03:30, and the 7-day window has to move.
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
