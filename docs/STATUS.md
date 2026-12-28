# LateMeter – status
Last updated: 2026-12-28. Steps 1–13 are done, step 13 being the final review and the preparation for
the defence. The newest change: the script for the defence, `docs/DEFENCE.md`.

The program keeps the official timetable of nine lines up to date in its database.
It also records when the vehicles of these lines reach their stops, and it can compute
four things from these records: the delays of a line by hour, a realistic timetable for
a stop, a ranking of the lines, and a map of where along its route a line loses time. A web
page in Bulgarian and English shows them with charts, a map and tables; they can also be
requested over HTTP as JSON. It runs on a laptop, in Docker and on Kubernetes, and every change
pushed to GitHub is tested and deployed by itself.

Before the first run, copy `.env.example` to `.env` and set a password. The easiest way to see
everything with a week of data is the demo mode (see "Demo mode" below).

## Working

### Web page
While the program runs, `http://localhost:8080` shows four tabs. "Line by hour" draws the
typical delay of a chosen line for every hour of the day, weekdays and weekends as two lines;
an hour with too few arrivals is left as a gap, and pointing at an hour shows how many arrivals
there were and from how many trips and days (192 arrivals can be only 13 trips on one day).
Each tab says in a sentence or two what its number means.
"Realistic timetable" finds a stop by its code or part of its name while you type and lists
every trip with its scheduled time, the time to expect (to the minute), the exact delay in
minutes and seconds, and on how many days the trip was seen; a trip seen on only 1 or 2 days is
grey and marked "few data". A trip never seen here says why when the data can tell: it starts
here, it ends here, the vehicles send no position at this stop (НДК), or it was measured at
other stops but not here; otherwise "no data". A switch chooses the typical or the cautious
(90%) estimate.
A stop can also be chosen by line, then direction, then the stop from a list in route order, or
with a click on a stop on the delay map; buttons above the table show all lines of the stop or
only one, and a stop chosen by line shows only that line. The address keeps the stop, the line
and the chosen day type and estimate (for example `#stop/204?line=TROLLEYBUS-6`), so the
page reloads with the same table and a link can be sent to someone.
Choosing a row opens a chart of that trip at that stop day by day: a bar per day, below zero
when it came early, and a dashed line of the estimate. "Ranking" shows the lines from the most to the least
punctual as a bar chart and a table, with the lines without enough data listed separately.
"Delay map" draws the route of a line on a map of Sofia and colours every stretch between two
stops by how much delay the line adds there (see below).
One period at the top applies to all four tabs; empty means the last 28 days. A БГ/EN switch
changes the language and is remembered; stop names stay as ЦГМ publishes them. The page works
without internet (the charts and map libraries are part of the program; only the streets under
the map need internet), reads well on a phone (on a narrow one the realistic timetable shows the
direction under the line and the delay under the expected time, so that it fits without
scrolling), follows the light or dark theme of the system, and credits the data source at the bottom. Try it with
`./mvnw spring-boot:run`, then open `http://localhost:8080`.

### Web API
While the program runs, the features and three helpers answer at `http://localhost:8080/api`:
the list of tracked lines (`/lines`), a search for stops by code or part of the name
(`/stops?query=септ`), a line's delays by hour (`/lines/TRAM/20/statistics`), a stop's
realistic timetable (`/stops/204/timetable?mode=percentile`), one trip of it day by day
(`/stops/204/lines/TROLLEYBUS/5/history?time=12:36:00`), the ranking (`/ranking`), the
heat map of a line (`/lines/TRAM/20/segments`), and the directions of a line with their stops in
order (`/lines/TRAM/20/directions`).
Without dates, the last 28 days are used; without a day type, the type of today's timetable (on 24
and 25 December the weekend one, as the vehicles run it). Delays
come as whole seconds and times as "HH:MM:SS", and every value says whether there was
enough data and how many arrivals it is based on; the line statistics, the ranking and the
heat map also say from how many trips and days. A wrong request gets a short code such
as UNKNOWN_STOP, or UNKNOWN_PATH for an address the API does not have, which the page
translates. Try it with `./mvnw spring-boot:run`, then open `http://localhost:8080/api/ranking` in a browser.
When it was built, on the data of 19 December, the API gave the same numbers as the services below.

### Statistics for a line by hour
For a chosen line and period, the program gives the typical delay (the median) and the
number of arrivals for every hour of the day, 0 to 23, separately for weekdays and
weekends. A night trip at 01:10 counts in hour 1, together with the other trips of its
own day. An hour with fewer than 3 arrivals is marked as "not enough data", because a
typical value from one or two arrivals would be misleading. Every hour also says from how many
trips and days its arrivals come, because one late trip is counted at each of its stops. Try it
on the "Line by hour" tab. In the check on the collected data of 19 December, tram 20 was late by
between 41 seconds and 1.5 minutes in most hours of the afternoon.

### Realistic timetable for a stop
For a chosen stop, day type and period, the program lists every trip with its scheduled
time and the time it can be expected. The passenger chooses how careful the estimate is:
the typical case (the median) or "on time in 9 out of 10 cases" (the 90th percentile, set
in `application.yml`). The estimate of a trip comes only from the same trip (the same line at
the same scheduled time), one arrival per day, even if ЦГМ has given the trip a new number in a
new timetable; other trips of the same hour never count. From 3 days the estimate is normal;
from 1 or 2 days it is still given, but marked as "few data"; a trip never seen has "no data".
The expected time is shown without its seconds, as the minute on the clock when the vehicle
comes (12:37:40 is 12:37), with the exact delay next to it. Try it on the "Realistic timetable"
tab. In the demo week, stop 1806 has an estimate for all 169 weekend trips; on weekdays, 143 trips
are normal and 127 "few data", because the demo has only two and a half weekdays.

### Ranking of the lines
For a chosen period, the program orders the tracked lines from the most to the least
punctual, by the typical delay without its sign, so that early and late arrivals do not
cancel each other out. It is one number for all hours, so it is smaller than the worst hour
of the line. Lines with fewer than 3 arrivals are listed last; the table also shows the number
of trips and days. Try it on the "Ranking" tab or over the web API. In the check on the collected
data of 19 December, trolleybus 6 was the most punctual (typically 1 minute 14 seconds off) and bus
604 the least (4 minutes 40 seconds).

### Where along the route a line loses time
For a chosen line, day type and period, the program takes every stretch between two
neighbouring stops of the route and computes how much delay the line typically adds there: the
delay at a stop minus the delay at the stop before it, for the same trip on the same day, as a
median by hour with at least 3 arrivals. The route of each direction is the one most trips
follow; the published data has no directions, so the program finds them itself. On the page,
each stretch is blue (the line catches up more than 30 seconds), green (no time lost, up to 15
seconds), yellow (up to 45 seconds), orange (up to a minute and a half) or red (more), and dashed
grey where there is too little data; a slider chooses the hour, pointing at a stretch
shows the number and how many arrivals it is based on, and a table under the map lists the same
numbers. The first and the last stretch are always grey, because arrivals at the first and the
last stop are not measured; the page says so under the legend. A stop where the vehicles stop
sending their position for more than a minute is never measured either: at НДК (1139) on
trolleybuses 5 and 7 they are silent for about 100 seconds. Such a stop is crossed by one
stretch between its two neighbours, marked "via <stop> – not measured there", instead of two
grey ones; its realistic timetable stays "no data". The streets come from OpenStreetMap, shown in grey by default so that their red and
orange roads are not mistaken for delays; a switch shows them in colour, and the page remembers
the choice. Without internet the route is still drawn. Try it on the "Delay map" tab: on nine days
of collected data, about two thirds of the stretch-hours are green and red marks a few places that
lose time every day, such as pl. Ruski pametnik → bul. Praga on trolleybuses 5 and 7.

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

### Measuring a delay
Given a scheduled time and the real moment of arrival, the program computes the
delay; an early arrival gives a negative one. It handles trips after midnight,
which the timetable writes as 25:10:00, and the days when the clock changes. Try
it with `./mvnw test`.

### Estimating the typical delay
Many delays are reduced to one number in two ways: the median (the typical case)
and a percentile, such as the 90th ("on time in 9 out of 10 cases"). One extreme
delay does not distort the median. Try it with `./mvnw test`.

### Importing the official timetable
At startup and every day at 04:30 the program downloads the timetable published by
the Sofia Urban Mobility Centre and stores the nine tracked lines: about 3,100 trips
and 400 stops. If the download fails or the file is damaged, the stored timetable
stays as it was. Try it with `./mvnw spring-boot:run`: after about 20 seconds the
log shows "Timetable import finished" with the numbers. It keeps the timetables that
run in the next 30 days on at least 5 dates, so the normal weekday trips stay over the
holidays; special timetables with 1–3 dates, such as 1 January or 29–31 December, are
left out, and their arrivals are not recorded.

### Database that sets itself up
PostgreSQL runs in Docker, and the application creates its five tables by itself
the first time it starts: four for the timetable and one for the history of
arrivals. Try it with `docker compose up -d postgres`, then `./mvnw spring-boot:run`. The
timetable tables are filled at startup, and the arrivals while the program runs.

### Storing the timetable and the arrivals
The program can save and read lines, stops, trips, scheduled times and arrivals.
The same arrival is never stored twice, and trips that leave the timetable are
marked inactive instead of deleted, so the history is kept. Try it against the
real database with `docker compose up -d postgres`, then `./mvnw verify -Pit`.

### Recording data for the demo
Started with `--latemeter.record.enabled=true`, the program records the arrivals as usual and
also saves the positions of the vehicles of the nine lines, from the same download, together
with the day's timetable of these lines, into the `recordings` folder. It can be stopped with
Ctrl+C and started again at any time, for example when a laptop goes to sleep; nothing already
written is lost. A whole weekday takes about 2.2 MB, a holiday or weekend day about 1.3 MB. Try it with
`java -jar target/latemeter-0.0.1-SNAPSHOT.jar --latemeter.record.enabled=true`: after 5 minutes
the log shows how many positions were saved for the demo.

### Demo mode
With `--spring.profiles.active=demo` the program needs no internet. It imports the recorded
timetable, replays the recorded positions through the normal measuring at startup, and treats
the last recorded day as "today", so the page shows that day without choosing dates. It
imports the timetables that ran on the recorded days, so a recording of several days works even
if the timetable changed in between (for example to the holiday one). It uses a
database schema of its own and never touches the collected data. Try it with a recording of
your own: `java -jar target/latemeter-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo
--latemeter.demo.recording=file:recordings/`.
The program carries a recording of a whole week, 21 December (from 12:38) to 28 December (until
12:30), 12 MB, so `java -jar target/latemeter-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo
--server.port=8081` shows it at `http://localhost:8081` after about 3 minutes. "Today" is 28
December, a weekend by its timetable (as were 24–27 December), so the page opens on weekends, where
almost every trip of the realistic timetable has 4–5 days. There are only two and a half weekdays,
so a weekday trip before about 12:30 has 2 days and is marked "few data"; later ones have 3. Tried
on 28 December with exactly that command: 228,947 arrivals from 39,566 downloads, none of an
unknown trip; the default is weekends and 1–28 December; all nine lines are ranked; a trolleybus 5
trip at stop 1806 shows its five weekend days. A second start stored nothing new. On four of the six
full days the demo has exactly as many arrivals as the program collected live; on the other two, a
few more (64 and 4).

### Several copies of the program
The address of the database comes from `POSTGRES_HOST` (`localhost` when it is not set), so the same
program can run next to its database in a container. Started with
`--latemeter.collection.enabled=false`, a copy only shows the page and the API and collects nothing;
it says so once in the log. Several such copies can then serve the page while exactly one collects.
Two addresses tell whether a copy is alive (`/actuator/health/liveness`) and ready for visitors
(`/actuator/health/readiness`); it is ready only after the timetable import at startup. Nothing
else about the inside of the program is shown. Try it with
`java -jar target/latemeter-0.0.1-SNAPSHOT.jar --server.port=8091 --latemeter.collection.enabled=false`:
`http://localhost:8091/actuator/health/readiness` answers 503 for about 20 seconds, then `UP`.

### The program in Docker
`docker compose up -d --build` starts the whole program in two containers: the database (the
official PostgreSQL 17 image) and the program itself, built from the project by its own image recipe.
They talk over a network of their own, and the data stays in a volume when the containers are removed.
The image holds only Java and the program, not the source code, the tools that built it or the
password, and the program in it does not run as the administrator (root). After about 20 seconds,
when the timetable is imported, `docker compose ps` shows the program as healthy. Tried on 25
December as a separate copy on ports 8090 and 5433, next to the running collector: it imported the
timetable and served the page and the API.

### The program on Kubernetes
`kubectl apply -k k8s` starts the program on the Kubernetes of Docker Desktop, with a database of its
own: two copies show the page and the API at `http://localhost:30080`, one more collects the arrivals,
and PostgreSQL keeps its files on a disk of the cluster that outlives its container. The settings are
in one place and the password in another, which only the cluster has: it is in no file of the
project. The program's image comes from GitHub Container Registry, where it is private, so the cluster
uses a key with read access that is created by hand once. Tried on 28 December: all four pods were
ready in under 40 seconds and the three copies imported the timetable at the same time without
errors; after the database pod was deleted, the new one had the same 59 arrivals and 3119 trips, and
the collection went on by itself; while the two web copies were replaced one by one, 195 requests
to the API all got an answer. The password was not in the files or in `kubectl describe`.

### Continuous integration and deployment
On every push and pull request GitHub Actions builds the program and runs all its tests, the
integration tests too, against a database of its own that lives only during the run. Then it builds
the Docker image; after a push to `main` it also publishes it to GitHub Container Registry, marked
with the commit it was built from and as `latest`. The image is private, because the organization
does not allow public packages: downloading it needs a GitHub key with read access. An image is
never published from code that failed its tests. The results are in the Actions tab of the
repository; the published image is under Packages. It ran on GitHub for the first time on 25
December, and passed.
After a push to `main`, when the image is published, a helper program on the same computer as the
cluster (a self-hosted runner) puts exactly that image on Kubernetes: the two web copies are replaced
one by one and the collector after them, and the run ends with the list of pods. The database
password comes from a secret kept by GitHub for this step only. Tried on 28 December on this computer
exactly as the helper will run it, with the image of the last commit: the pods were replaced in under
a minute, the data stayed and the password file was deleted at the end. The first real run on GitHub,
after the push of 28 December, passed, and the cluster has run that commit's image since.
The history of the deployments on Kubernetes names the commit of every version, so going back to the
version before is a single command and it is clear which code that is. Not yet tried on GitHub: it
comes with the next push.

### Automated tests
`./mvnw test` runs 370 tests in a few seconds, without a database or internet
access once the libraries are downloaded. Besides the business logic, they check that wrong
values (a line without a number, a stop outside the map, an hour 24) are refused at once, and
which services the import keeps. They also check that the Bulgarian and the
English texts of the page have the same entries, that every code the API can return
has a translation, that every file the page loads is part of the program, each library
with its license, that the browser always gets the current page after an update
instead of an old copy from its cache, and that the Docker, CI and Kubernetes files keep their rules
(the data volume, no password in them, a normal user, publishing and deploying only from main, one
collector, the database on a persistent volume). `./mvnw verify -Pit` also runs 21
integration tests against PostgreSQL, in a separate schema, so collected data is
not touched.

### Documentation
The README explains what the program does, how to run it and the demo, the layers with a
diagram, and the two design patterns, each with its problem, why it fits and where it is in the
code; then the web API, the deployment, the four limitations (the fourth: a stop without positions
for more than a minute, such as НДК), and credits ЦГМ (CC BY 4.0), Chart.js (MIT), Leaflet
(BSD-2-Clause) and OpenStreetMap. `docs/DECISIONS.md` lists every important decision with what was
rejected and why. `docs/DEFENCE.md` is the plan for the defence: the live demo from a push to the
new version on Kubernetes, the demo of the analyses, and short answers to the likely questions.

## Not yet implemented
Nothing of the plan: steps 1–13 are done. Left for later, on purpose: a Kubernetes account with less
power for the helper that deploys (see `docs/DEFENCE.md`, "What I would improve").
