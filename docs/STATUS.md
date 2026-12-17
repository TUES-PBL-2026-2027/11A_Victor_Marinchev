# LateMeter – status
Last updated: 2026-12-17, after step 3

The foundation is ready: the database, the delay rules and the storage. The
program does not collect or show any data yet.

Before the first run, copy `.env.example` to `.env` and set a password.

## Working

### Database that sets itself up
PostgreSQL runs in Docker, and the application creates its five tables by itself
the first time it starts: four for the timetable and one for the history of
arrivals. Try it with `docker compose up -d`, then `./mvnw spring-boot:run`. The
tables are still empty; the timetable import (step 4) will fill them.

### Measuring a delay
Given a scheduled time and the real moment of arrival, the program computes the
delay; an early arrival gives a negative one. It handles trips after midnight,
which the timetable writes as 25:10:00, and the days when the clock changes. Try
it with `./mvnw test`; real arrivals will come with the collection (step 5).

### Estimating the typical delay
Many delays are reduced to one number in two ways: the median (the typical case)
and a percentile, such as the 90th ("on time in 9 out of 10 cases"). One extreme
delay does not distort the median. Try it with `./mvnw test`; passengers will see
the results once the analysis is ready (steps 6–8).

### Storing the timetable and the arrivals
The program can save and read lines, stops, trips, scheduled times and arrivals.
The same arrival is never stored twice, and trips that leave the timetable are
marked inactive instead of deleted, so the history is kept. Try it against the
real database with `docker compose up -d`, then `./mvnw verify -Pit`.

### Automated tests
`./mvnw test` runs 52 tests in a few seconds, without a database or internet
access once the libraries are downloaded. `./mvnw verify -Pit` also runs 13
integration tests against PostgreSQL, in a separate schema, so collected data is
not touched.

### Continuous integration
GitHub Actions is set up to build the project and run the unit tests on every push
and pull request. The results are in the Actions tab of the repository. The
integration tests run only locally, to keep CI fast and simple.

## Not yet implemented
- Import of the official timetable (step 4)
- Automatic recording of delays from the real-time data (step 5)
- Statistics for a line by hour, for weekdays and weekends (steps 6–8)
- Realistic timetable for a stop (steps 6–8)
- Ranking of the tracked lines by punctuality (steps 6–8)
- REST API for the three passenger features (steps 6–8)
- Web page with charts (step 9)
- Bulgarian and English interface (step 9)
- Demo mode with recorded data, without internet (step 10)
- README with instructions, architecture diagram and design patterns (step 10)
