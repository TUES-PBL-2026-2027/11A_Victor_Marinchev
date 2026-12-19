# LateMeter – status
Last updated: 2026-12-19, after step 5

The program keeps the official timetable of nine lines up to date in its database.
It also records when the vehicles of these lines reach their stops. It does not show the
delays yet.

Before the first run, copy `.env.example` to `.env` and set a password.

## Working

### Recording the arrivals
Every 15 seconds the program downloads where all vehicles are and notices when a vehicle
of a tracked line reaches a stop. The moment is stored and compared with the timetable, so
a late vehicle gets a positive delay. If a download fails, the program goes on with the
next one. Try it with `./mvnw spring-boot:run` while the transport is running: every five
minutes the log shows how many arrivals were recorded. It was tried on a weekday evening
and on a Saturday afternoon: in 10 minutes it recorded about 290 arrivals on all nine
lines, with delays between 2 minutes early and 13 minutes late. The first and the last
stop of a trip are not recorded, because the published data does not show when a vehicle
reaches them.

### Database that sets itself up
PostgreSQL runs in Docker, and the application creates its five tables by itself
the first time it starts: four for the timetable and one for the history of
arrivals. Try it with `docker compose up -d`, then `./mvnw spring-boot:run`. The
timetable tables are filled at startup, and the arrivals while the program runs.

### Importing the official timetable
At startup and every day at 04:30 the program downloads the timetable published by
the Sofia Urban Mobility Centre and stores the nine tracked lines: about 3,100 trips
and 400 stops. If the download fails or the file is damaged, the stored timetable
stays as it was. Try it with `./mvnw spring-boot:run`: after about 20 seconds the
log shows "Timetable import finished" with the numbers. Special one-day timetables,
such as the one for 1 January, are left out.

### Measuring a delay
Given a scheduled time and the real moment of arrival, the program computes the
delay; an early arrival gives a negative one. It handles trips after midnight,
which the timetable writes as 25:10:00, and the days when the clock changes. Try
it with `./mvnw test`.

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
`./mvnw test` runs 110 tests in a few seconds, without a database or internet
access once the libraries are downloaded. `./mvnw verify -Pit` also runs 17
integration tests against PostgreSQL, in a separate schema, so collected data is
not touched.

### Continuous integration
GitHub Actions is set up to build the project and run the unit tests on every push
and pull request. The results are in the Actions tab of the repository. The
integration tests run only locally, to keep CI fast and simple.

## Not yet implemented
- Statistics for a line by hour, for weekdays and weekends (steps 6–8)
- Realistic timetable for a stop (steps 6–8)
- Ranking of the tracked lines by punctuality (steps 6–8)
- REST API for the three passenger features (steps 6–8)
- Web page with charts (step 9)
- Bulgarian and English interface (step 9)
- Demo mode with recorded data, without internet (step 10)
- README with instructions, architecture diagram and design patterns (step 10)
