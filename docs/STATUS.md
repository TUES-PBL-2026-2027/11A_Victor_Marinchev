# LateMeter – status
Last updated: 2026-12-21, after step 7

The program keeps the official timetable of nine lines up to date in its database.
It also records when the vehicles of these lines reach their stops, and it can compute
three things from these records: the delays of a line by hour, a realistic timetable for
a stop, and a ranking of the lines. They can be requested over HTTP as JSON; there is no
web page for them yet.

Before the first run, copy `.env.example` to `.env` and set a password.

## Working

### Web API
While the program runs, the three features and two helpers answer at `http://localhost:8080/api`:
the list of tracked lines (`/lines`), a search for stops by code or part of the name
(`/stops?query=септ`), a line's delays by hour (`/lines/TRAM/20/statistics`), a stop's
realistic timetable (`/stops/204/timetable?mode=percentile`) and the ranking (`/ranking`).
Without dates, the last 28 days are used; without a day type, the type of today. Delays
come as whole seconds and times as "HH:MM:SS", and every value says whether there was
enough data and how many arrivals it is based on. A wrong request gets a short code such
as UNKNOWN_STOP, which the future page will translate. Try it with
`./mvnw spring-boot:run`, then open `http://localhost:8080/api/ranking` in a browser.
For 19 December, the API gives the same numbers as the check after step 6.

### Statistics for a line by hour
For a chosen line and period, the program gives the typical delay (the median) and the
number of arrivals for every hour of the day, 0 to 23, separately for weekdays and
weekends. A night trip at 01:10 counts in hour 1, together with the other trips of its
own day. An hour with fewer than 3 arrivals is marked as "not enough data", because a
typical value from one or two arrivals would be misleading. Try it with
`./mvnw test`. On the data of 19 December, tram 20 was late by between 41 seconds and
1.5 minutes in most hours of the afternoon.

### Realistic timetable for a stop
For a chosen stop, day type and period, the program lists every trip with its scheduled
time and the time it can be expected. The passenger chooses how careful the estimate is:
the typical case (the median) or "on time in 9 out of 10 cases" (the 90th percentile, set
in `application.yml`). An estimate needs at least 3 arrivals of the same line at that stop
in the same hour; otherwise the trip is marked as "not enough data". Try it with
`./mvnw test`. With one day of data, about half of the trips at a busy stop already have
an estimate.

### Ranking of the lines
For a chosen period, the program orders the tracked lines from the most to the least
punctual, by the typical delay without its sign, so that early and late arrivals do not
cancel each other out. Lines with fewer than 3 arrivals are listed last. Try it with
`./mvnw test`, or over the web API. On 19 December trolleybus 6 was the most punctual (typically 1 minute
14 seconds off) and bus 604 the least (4 minutes 40 seconds).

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
delay does not distort the median. Try it with `./mvnw test`.

### Storing the timetable and the arrivals
The program can save and read lines, stops, trips, scheduled times and arrivals.
The same arrival is never stored twice, and trips that leave the timetable are
marked inactive instead of deleted, so the history is kept. Try it against the
real database with `docker compose up -d`, then `./mvnw verify -Pit`.

### Automated tests
`./mvnw test` runs 176 tests in a few seconds, without a database or internet
access once the libraries are downloaded. `./mvnw verify -Pit` also runs 19
integration tests against PostgreSQL, in a separate schema, so collected data is
not touched.

### Continuous integration
GitHub Actions is set up to build the project and run the unit tests on every push
and pull request. The results are in the Actions tab of the repository. The
integration tests run only locally, to keep CI fast and simple.

## Not yet implemented
- Web page with charts (step 8)
- Bulgarian and English interface (step 8)
- Demo mode with recorded data, without internet (step 9)
- README with instructions, architecture diagram and design patterns (step 9)
- Final review and preparation for the defence (step 10)
