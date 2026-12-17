# LateMeter

A Java application that measures the delays of public transport in Sofia and
builds a realistic timetable. It compares the real-time vehicle positions from
the Sofia Urban Mobility Centre (ЦГМ, GTFS Realtime) with the static timetable
(GTFS). This is a software-development course project that will be defended
in front of teachers.

The specification is in `docs/`: the project proposal, the E/R model and
schema, `V1__init.sql` and the grading criteria. Follow them and do not change
the technologies, the schema or the architecture without asking.

## Decisions that do not change
- Java 21, Spring Boot 4.2, PostgreSQL in Docker, Spring JDBC (JdbcClient) + Flyway
- Build: Maven Wrapper + Docker Compose; GitHub Actions CI runs `./mvnw verify`
- Layers: api/scheduler → service → data; model is used by all of them;
  no layer calls the layer above it. Configuration lives in the config package.
- Patterns: Strategy (DelayEstimator) and Adapter (RealtimeFeed), in the classic
  form from refactoring.guru. Other patterns only if I ask.
- Tests: JUnit 6.1.3 (Jupiter, version managed by Spring Boot 4.2), no Mockito.
  Instead of the database: InMemory*Repository; RepositoryContract checks that
  they behave like the JDBC versions.
- The time zone is defined only in `ServiceTime.SOFIA` (Europe/Sofia). Exception:
  `TZ` in compose.yaml, because the database container cannot read a Java constant.
- The delay is computed only by `ArrivalObservation.delay()` (the GTFS
  "noon minus 12h" rule), never in SQL. Median and percentile are in Java.
- Trips are never deleted: they become `active = false`.
- `V1__init.sql` and its copy in docs/ are never changed, not even the comments
  (Flyway checksum); schema changes go in a new migration.

## Data
- Static GTFS: https://gtfs.sofiatraffic.bg/api/v1/static
- Real time: https://gtfs.sofiatraffic.bg/api/v1/vehicle-positions
- Source: Sofia Urban Mobility Centre (ЦГМ), license CC BY 4.0 – the README
  must credit the source.
- Tracked lines are in `application.yml` (number + vehicle type). A new line =
  one new entry + restart.

## Documentation
When unsure how something works, check the official source for the exact
version in pom.xml (or the library's source code), not memory or old
examples – Spring Boot 4.x and Spring 7.x are new.
- GTFS: https://gtfs.org/documentation/schedule/reference/
- GTFS Realtime: https://gtfs.org/documentation/realtime/reference/
- Spring Boot: https://docs.spring.io/spring-boot/
- Spring Framework (JdbcClient): https://docs.spring.io/spring-framework/reference/
- Flyway: https://documentation.red-gate.com/flyway
- JUnit: https://docs.junit.org/current/user-guide/
- Patterns: https://refactoring.guru/design-patterns

## Agreed details
- Day type: WEEKEND if the service runs only on Saturday and/or Sunday,
  otherwise WEEKDAY.
- Re-import: update and add; a trip missing from the new timetable → active=false.
- A tracked line missing from the timetable: warning in the log, continue.
- If GTFS cannot be downloaded, the ZIP is empty, or it has none of the tracked
  lines – the import stops and deactivates nothing.
- Arrival at stop N: the first STOPPED_AT snapshot for N; if none is seen –
  the first snapshot heading to N+1 (the delay may come out slightly larger –
  note it in the README). Skipped stops are not recorded. No distance-based
  detection if the feed provides current_stop_sequence (to be checked in step 5).
- The last position of each vehicle is kept in memory, not in the database.
- A duplicate observation (same trip, stop and service date) is skipped; the
  first one is kept.
- Service date: start_date from the feed, otherwise the closest by timetable.
- Use case 2: grouped by scheduled hour 0–23.
- Use case 3: by line + stop + hour + day type; minimum 3 observations;
  two modes – median and percentile (90, from configuration; nearest-rank).
- Use case 4: median of the absolute delay via DelayEstimator.
- Demo: RecordedFeed reads JSON snapshots (written by the record profile);
  a reduced GTFS ZIP in src/main/resources/demo/; a local chart.umd.min.js.
- The web page is in Bulgarian and English: BG/EN switch, Bulgarian by default,
  the choice is remembered in the browser. Two dictionaries (bg, en) in the static
  page (step 9). The API returns data and error codes (e.g. NOT_ENOUGH_DATA),
  never sentences (steps 6–8). Stop names come from ЦГМ and are not translated.
- The database password is in `.env`; only `.env.example` is in the repo.

## Tests
- `./mvnw test` – unit tests, no database (also in CI).
- `docker compose up -d` and `./mvnw verify -Pit` – integration tests against
  PostgreSQL, in a separate schema `latemeter_it`.

## How we work
- One step at a time; the next one only when I say so.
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
- Keep this file short; if it grows past ~100 lines, suggest what to cut.
- Record every important decision (technology, approach, rejected alternative)
  as a short entry in docs/DECISIONS.md: date, what, what was rejected and why.
  No session details – the code history is in Git.

## Progress
Step 3 of 10 is done; next is step 4 (GTFS import). Details: docs/STATUS.md
