# LateMeter

A Java application that measures the delays of public transport in Sofia and builds a realistic
timetable, by comparing the real-time vehicle positions of ЦГМ (GTFS Realtime) with the static
timetable (GTFS). A software-development course project that will be defended in front of teachers.

The specification is in `docs/`: the project proposal, the E/R model and schema,
`V1__init.sql` and the grading criteria. Follow them; do not change the technologies,
the schema or the architecture without asking. Reasons for the rules: `docs/DECISIONS.md`.

## Decisions that do not change
- Java 21, Spring Boot 4.2, PostgreSQL in Docker, Spring JDBC (JdbcClient) + Flyway
- Build: Maven Wrapper + Docker Compose; GitHub Actions CI runs `./mvnw verify -Pit` (own PostgreSQL)
- Layers: api/scheduler → service → data; model is used by all of them;
  no layer calls the layer above it. Configuration lives in the config package.
- Patterns: Strategy (DelayEstimator) and Adapter (RealtimeFeed), in the classic
  form from refactoring.guru. Other patterns only if I ask.
- Tests: JUnit 6.1.3 (Jupiter, version managed by Spring Boot 4.2), no Mockito.
  Instead of the database: InMemory*Repository; RepositoryContract checks that
  they behave like the JDBC versions.
- The time zone is defined only in `ServiceTime.SOFIA`; exception: `TZ` of the PostgreSQL container.
- The delay is computed only by `ArrivalObservation.delay()` (the GTFS
  "noon minus 12h" rule), never in SQL. Median and percentile are in Java.
- Trips are never deleted: they become `active = false`.
- `V1__init.sql` and its copy in docs/ are never changed, not even the
  comments; schema changes go in a new migration.

## Data
- https://gtfs.sofiatraffic.bg/api/v1/static (GTFS), …/api/v1/vehicle-positions (real time)
- Source: Sofia Urban Mobility Centre (ЦГМ), license CC BY 4.0 – the README must credit the source.
- Tracked lines are in `application.yml` (number + vehicle type). A new line = one new entry + restart.

## Documentation
When unsure how something works, check the official source for the exact version in pom.xml (or the
library's source code), not memory or old examples: gtfs.org (Schedule and Realtime reference),
docs.spring.io (Boot, Framework), documentation.red-gate.com/flyway, docs.junit.org, refactoring.guru,
kubernetes.io/docs, docs.docker.com, docs.github.com/actions.

## Agreed details
- Day type: WEEKEND if more than half of the service's dates are Saturday or
  Sunday, otherwise WEEKDAY. The analysis takes it from the trip, not from the date.
- Import at startup and daily at 04:30, in one transaction. Only tracked lines
  that have trips; only services that run in the next 30 days and have at least
  5 dates (special timetables have 1–3).
- Re-import: update and add; a trip missing from the new timetable → active=false.
  A known trip with a changed time or without a stop: warning in the log.
- A tracked line missing from the timetable: warning in the log, continue.
- If the GTFS download fails, the ZIP is empty or has none of the tracked lines:
  the import stops and deactivates nothing.
- Arrival at stop N: the first snapshot in which stop_id changes from N to N+1, at the
  vehicle's timestamp; only a change actually seen counts (60 s limit). Not the first or
  last stop. Feed every 15 s. Details: DECISIONS.md, step 5.
- The README must mention four limitations: no delays on days with a special
  timetable (under 5 dates: 29–31 Dec, 1 Jan); no delays for the first and the last stop of a trip;
  the moment of arrival is known to about 15 seconds; no delays at a stop where the vehicles send no
  position for over a minute (НДК 1139 on trolleybuses 5 and 7).
- A duplicate observation (same trip, stop and service date): the first one is kept.
- Service date: start_date from the feed, otherwise the closest by timetable.
- Use case 2: by scheduled hour, always 0–23 for both day types; an hour with 0–2
  observations is NOT_ENOUGH_DATA with the count (minimum 3, as in use cases 3 and 4).
- Use case 3: one row per active trip of the day type; the caller passes the DelayEstimator.
  Only by trip = line + stop + scheduled clock time + day type (not trip_id), the first arrival
  of each day; no fallback to the hour (removed, no `basis`). 3+ days OK; 1–2 days FEW_DATA with
  the value (grey + "few data" tag); none → NOT_ENOUGH_DATA + `noData` if known (FIRST_STOP,
  LAST_STOP, STOP_NOT_MEASURED, MEASURED_ELSEWHERE; shown instead of "no data"). Median or
  percentile (nearest-rank, `latemeter.analysis.percentile` = 90). Page: time to the minute (truncated), delay, days.
- Use case 4: median of the absolute delay via DelayEstimator; minimum 3, lines with fewer
  come last with NOT_ENOUGH_DATA; ties keep the order of application.yml.
- Use cases 2, 4 and the heat map also give `trips` (trip_id + service date) and `days` (a
  `Coverage` next to the estimate); the minimum still counts observations. Page: "192 наблюдения ·
  13 курса · 1 ден", trips left out when equal to the observations. Each tab: a 1–2 sentence hint.
- Recording (step 9): flag `latemeter.record.enabled` (default false), not a profile. With it the
  collection also records, from the same download of each round. May stop and start at any time
  (laptop asleep). Writes `recordings/` (not in Git): tracked lines only, gzip JSON lines, a new
  file every hour and every start; gtfs-<day>.zip of the tracked lines, the day changing at 04:00.
- Demo profile (step 9): schema `latemeter_demo`; the whole recording is replayed at startup;
  Clock fixed at the last snapshot (with a test); imports the newest saved GTFS, with the import
  window = the recorded days (from the day before the first), not today + 30 (with a test). Demo
  data in the repo at most ~25 MB: 21.12 12:38–28.12 12:30 + gtfs-2026-12-28.zip (12 MB in all); not in the image.
- API (step 7): query parameters are read as text by `RequestParameters`; blank = missing.
  Wrong path → 404 UNKNOWN_LINE/UNKNOWN_STOP (another path under /api/: UNKNOWN_PATH); wrong
  query → 400 INVALID_PARAMETER (with the parameter's name) or INVALID_PERIOD. Defaults: 28 days
  up to today (Clock bean), at most 366; dayType of today's timetable (WEEKEND if a weekend
  service runs today, e.g. 24–25.12; by the day of the week without any; demo: its last day;
  `ServiceCalendar`); mode median. StopController chooses the estimator bean by mode.
- API format: delaySeconds whole seconds (half up), times "HH:MM:SS" as clock times
  (25:10 → 01:10:00); every answer repeats the period, day type and mode it used.
- Trip history (step 10): `/api/stops/{id}/lines/{type}/{number}/history?time=HH:MM:SS` (clock
  time, strict), same dayType/mode/period; days by date + the trip's estimate, as in its row.
  Page: the row opens a bar chart by day (early below zero) + dashed line of the chosen mode.
- Heat map (step 11): `/api/lines/{type}/{number}/segments`, 2 directions × 24 h. Added delay = delay at N
  − at the previous stop, same trip and day, neighbours only (or across one stop with no arrival in the period
  whose two neighbours have some: `viaStopId`); median, min 3. Directions: most frequent variant,
  then the most frequent ending elsewhere. Local Leaflet + OSM tiles; colours and grey tiles: DECISIONS.md.
- Stop choice: search (stops of active trips, code or part of the name, case ignored, at most 20), line →
  direction → stop (`/directions`, the map's routes) or a map stop click (→ filter on that line; "All" + each
  line, hidden for one line). Address `#stop/{id}?line=TRAM-20` (internal id; + dayType, mode when chosen).
- The web page has a BG/EN switch: Bulgarian by default, remembered in the browser,
  two dictionaries in the static page (step 8). The API returns data and error codes
  (e.g. NOT_ENOUGH_DATA), never sentences (steps 6–7). Stop names are not translated.
- Web page (step 8): static files in `static/`, plain JS, no npm/build; Chart.js 4.x local in
  `static/vendor` with its license. One period for all tabs; blank fields are left out and the
  answer fills them in. API data only via textContent. Delay "+1:54 мин"; ranking unsigned.
  i18n.js: one `"key": "value"` per line, checked by PageTranslationsTest (also "90%" vs config).
  Under 480 px the timetable shows the headsign under the line and the delay under the expected time.

## Deployment (step 12, ВОТ)
- One image (multi-stage, non-root); latemeter-web (2 replicas, RollingUpdate, `latemeter.collection.enabled
  =false`) and latemeter-collector (1, Recreate). Every pod imports (fills ServiceCalendar). Probes: Actuator.
- Docker Desktop Kubernetes, `k8s/` + kustomize: own PostgreSQL 17 (StatefulSet, PV + PVC), ConfigMap, NodePort
  30080; the password only in the Secret latemeter-db (from the ignored k8s/secret.env). The GHCR package is
  private: pull Secret ghcr-pull, made by hand, never in the repo. CI: test (-Pit) → GHCR, tag = SHA → self-hosted deploy.
- compose.yaml: volume `latemeter-data` is never renamed (the collected data).

## How we work
- One step at a time; the next one only when I say so.
- Every step comes with tests for the new code: JUnit with in-memory repositories;
  the real database only when the test is impossible without it.
- Before the report: `./mvnw test` (unit, no database) and, with `docker compose up -d postgres`,
  `./mvnw verify -Pit` (also the integration tests, schema `latemeter_it`).
- After each step: what you did, how to run it, what to check.
- Explain to me briefly in Bulgarian – I have to defend it.
- Everything for developers is in English: code, names, comments, logs, exceptions,
  documents. Exception: `V1__init.sql` (see above). Comments short, only "why".
- You do not commit; you suggest a commit message.
- If something is unclear or contradictory – ask, do not assume.

## Maintaining this file
- At the end of each step, update the "Progress" line and docs/STATUS.md
  (what the program can do, written for people) yourself.
- Add every new decision we make together to the matching section.
- Do not change or remove an existing decision without my explicit "yes".
- Keep this file short; if it grows past ~140 lines, suggest what to cut.
- Record every important decision (technology, approach, rejected alternative)
  as a short entry in docs/DECISIONS.md: date, what, what was rejected and why.
  No session details – the code history is in Git.

## Progress
Steps 1–12 done (9: demo data 21–28.12 in the JAR, not in the image; 12: deployed from CI on 28.12).
Step 13 (final review, defence) in 7 parts, each its own commit: 1 documents – done; next: 2 – small
clean-ups in the code. Details: docs/STATUS.md
