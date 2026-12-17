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
- **Day type is a column in trips: WEEKEND if the service runs only on Saturday
  and/or Sunday, otherwise WEEKDAY.**
  Rejected: copying the GTFS calendar tables. Limitation: a public holiday on a
  weekday counts as a weekday.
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
