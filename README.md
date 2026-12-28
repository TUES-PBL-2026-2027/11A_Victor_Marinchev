# LateMeter

LateMeter measures how late the public transport in Sofia really is and builds a realistic
timetable from it. Every 15 seconds it reads where the vehicles of nine tracked lines are
(GTFS Realtime), notices when a vehicle reaches a stop, and compares that moment with the
official timetable (GTFS). From the collected arrivals it gives:

- **the delays of a line by hour** (0–23, weekdays and weekends);
- **a realistic timetable for a stop**: for every trip, the scheduled time and the time to
  expect, as the typical case (median) or a cautious one (90th percentile). The estimate of a
  trip comes only from the same trip on earlier days, one arrival per day; with 1–2 days it is
  shown but marked as "few data". A chart shows the delay of one trip day by day. A stop is
  found by its name or code, or by line → direction → stop along the route, or with a click on
  the map; the table can show one line only, and the address keeps the choice
  (`#stop/204?line=TROLLEYBUS-6`), so a link can be shared;
- **a ranking of the lines** from the most to the least punctual;
- **a heat map of a line**: on a map of its route, how much delay it adds between each two
  neighbouring stops, by hour, so that it shows where along the route time is lost. A stop
  that is never measured is crossed by one segment between its two neighbours.

A web page in Bulgarian and English shows them as charts, a map and tables; a REST API gives
them as JSON. A demo mode replays recorded days, so everything works without internet (the map
then shows the route without the streets).

Built with Java 21, Spring Boot 4.2 (Web MVC, JDBC with `JdbcClient`, scheduling, Actuator),
PostgreSQL 17 with Flyway, gtfs-realtime-bindings and JUnit 6; the page is plain JavaScript with
Chart.js and Leaflet. It runs in Docker and on Kubernetes, deployed by GitHub Actions. The design
documents are in [docs/](docs/): the project proposal (`LateMeter.pdf`), the E/R model and schema,
the decision log [docs/DECISIONS.md](docs/DECISIONS.md) and the defence script
[docs/DEFENCE.md](docs/DEFENCE.md).

## Running it

Requirements: Java 21 and Docker. Maven is not needed: the project uses the Maven Wrapper
(`./mvnw`; on Windows `mvnw.cmd`). Run the commands from the project folder: the application reads
the password from `.env` there.

```sh
cp .env.example .env          # then set POSTGRES_PASSWORD in .env (Windows: copy .env.example .env)
docker compose up -d postgres # PostgreSQL 17 only
./mvnw spring-boot:run
```

Open http://localhost:8080. At startup the application creates its tables (Flyway), imports
the timetable of the tracked lines (about 20 seconds) and starts collecting. The timetable is
imported again every day at 04:30. The tracked lines are in `src/main/resources/application.yml`;
adding a line is one more entry there and a restart.

The database is found by `POSTGRES_HOST` (default `localhost`), `POSTGRES_DB`, `POSTGRES_USER` and
`POSTGRES_PASSWORD`, from the environment or `.env`. With `--latemeter.collection.enabled=false` (or
`LATEMETER_COLLECTION_ENABLED=false`) a copy only serves the page and the API, so that several copies
can run while one collects. `/actuator/health/liveness` and `/actuator/health/readiness` say whether it
is alive and ready; it is ready after the import at startup.

## Running in Docker

The database and the application run in separate containers. The database is the official
`postgres:17` image. The application's image is built by the `Dockerfile` in two stages: the JDK and
the Maven Wrapper build the JAR, and only the JRE and the JAR, in layers, go into the image, which runs
as the user `latemeter`, not root. `.dockerignore` lets only `pom.xml`, the wrapper and `src/main`
into the build, without the demo recording, so `.git`, `.env`, `target/` and the recordings never
reach the image.

```sh
cp .env.example .env          # then set POSTGRES_PASSWORD in .env
docker compose up -d --build  # PostgreSQL and LateMeter on their own network
docker compose ps             # wait until the app is "healthy": after the import, about 20 s
```

Open http://localhost:8080. The application finds the database by its service name, `postgres`, on
the network `backend`. The data is in the volume `latemeter-data` and stays after
`docker compose down`; only `docker compose down -v` deletes it. `APP_PORT` and `POSTGRES_HOST_PORT` in
`.env` change the ports of the Compose containers on this machine, for example for a second copy:
`docker compose -p latemeter-check up -d` with other ports has its own containers, network and volume.
`./mvnw spring-boot:run` and the integration tests always use the database on port 5432.

## Running on Kubernetes

The manifests in [k8s/](k8s/) run LateMeter on a local cluster (Docker Desktop with Kubernetes
turned on; give Docker Desktop 6 GB of memory), with a database of its own, apart from the one of
Docker Compose:

| File | What it creates |
|---|---|
| `namespace.yaml` | the namespace `latemeter` |
| `config.yaml` | ConfigMap `latemeter-config`: database host, name and user, the database's time zone |
| `postgres-storage.yaml` | PersistentVolume `latemeter-postgres` (a directory of the node, `Retain`) and its claim `postgres-data` |
| `postgres.yaml` | StatefulSet `postgres` (`postgres:17`, 1 pod) and its ClusterIP Service `postgres` |
| `web.yaml` | Deployment `latemeter-web` (2 pods, the page and the API, no collection, RollingUpdate) and the NodePort Service on port 30080 |
| `collector.yaml` | Deployment `latemeter-collector` (1 pod that collects, `Recreate`, so never two at once) |
| `kustomization.yaml` | puts them together, makes the Secret `latemeter-db` from `k8s/secret.env`, sets the image tag and the change cause shown by `rollout history` |

The password is in no file of the repository: `k8s/secret.env` is ignored by Git. The image is pulled
from GitHub Container Registry, where the package is private, with the Secret `ghcr-pull`, created by
hand once, with a personal access token (classic) that has only `read:packages`. So these steps need a
GitHub account with read access to the package of the organization; without it, use Docker Compose
above, which builds the same image locally.

```sh
cp k8s/secret.env.example k8s/secret.env     # then set POSTGRES_PASSWORD, a new one
kubectl apply -f k8s/namespace.yaml
kubectl -n latemeter create secret docker-registry ghcr-pull --docker-server=ghcr.io \
  --docker-username=<GitHub user> --docker-password=<token with read:packages>
kubectl apply -k k8s
kubectl -n latemeter rollout status deployment/latemeter-web
```

Open http://localhost:30080. Every pod waits for the database, imports the timetable at startup and
is ready after it, about 20 s; Flyway lets only one of them create the tables. Useful commands:

```sh
kubectl -n latemeter get pods,svc,pv,pvc
kubectl -n latemeter logs deployment/latemeter-web          # "Collection is off"
kubectl -n latemeter rollout restart deployment/latemeter-web   # replaces the pods one by one
kubectl -n latemeter delete pod postgres-0                  # a new pod finds the same data
```

## Demo mode

The demo needs no internet, only the database. It imports a recorded timetable, replays
recorded vehicle positions through the normal collection at startup, and treats the last
recorded day as "today". It imports the services that ran on the recorded days, not those of
the next 30 days, so that the trips of the first recorded days are known:

From the project folder, with `.env` as in "Running it":

```sh
docker compose up -d postgres
./mvnw package                # also runs the unit tests; -DskipTests leaves them out
java -jar target/latemeter-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8081
```

When the log says `Demo ready` (after about 3 minutes), open http://localhost:8081. The demo uses
its own database schema, `latemeter_demo`, so it never mixes with the collected data. Starting it
again stores nothing new. Port 8081 leaves 8080 to a normal copy, such as the one of Docker Compose.

The recording in `src/main/resources/demo/` (12 MB) covers Monday 21 December 2026 from 12:38 to
Monday 28 December 12:30, with one gap on the 21st (13:16–14:23), and the timetable saved on the 28th.
"Today" is 28 December, which ran the weekend timetable, as did 24–27 December; so the page opens on
weekends, where nearly every trip has 4–5 days. The weekdays are only the 21st (afternoon), 22nd and
23rd: in the weekday realistic timetable a trip before about 12:30 has only 2 days and is shown as
"few data" (`FEW_DATA`), while the afternoon and evening trips have 3. The recording is not part of
the Docker image (`.dockerignore`): the containers collect live.

The recording was made by the application itself:

```sh
java -jar target/latemeter-0.0.1-SNAPSHOT.jar --latemeter.record.enabled=true
```

With this flag the application collects as usual and also writes, from the same downloads,
the positions of the tracked lines and the day's timetable into `recordings/`. It can be
stopped with Ctrl+C and started again at any time. To replay such a folder:
`--spring.profiles.active=demo --latemeter.demo.recording=file:recordings/`.

## Architecture

```
        browser: the page (static HTML + JavaScript, Chart.js, Leaflet)
                      |  HTTP, JSON
                      v
     api (REST controllers)        scheduler (timers, import at startup, demo replay)
                      \                /
                       v              v
     service           business logic: collection, timetable import, the four analyses
                       |      uses service.estimation (Strategy: median or percentile)
                       v
     data              repositories: interfaces + Spring JDBC      feeds: GTFS, GTFS Realtime,
                       |                                             recordings (Adapter)
                       v                                             |
              PostgreSQL (Flyway creates the tables)        ЦГМ: gtfs.sofiatraffic.bg

  model: plain records used by all layers          config: creates and wires the objects
```

A layer only calls the layer below it: the controllers and the scheduler only read a request or a
timer and call a service; the services hold the rules and know the repositories and feeds only by
their interfaces; all SQL is in `data.repository.jdbc`. The page is a client of the API and holds no
rules. The delay is computed in one place, `ArrivalObservation.delay()`, never in SQL; the median and
the percentile are computed in Java. The unit tests replace the JDBC repositories with in-memory
ones, which shows that the database can be replaced without touching the business logic.

## Design patterns

Two patterns from [refactoring.guru](https://refactoring.guru/design-patterns), each where it solves a
problem of this project.

### Strategy: how many delays become one number

- **Problem.** The "typical delay" can be computed in more than one way. An average is pulled away by
  one breakdown; a passenger in a hurry wants a cautious estimate ("on time in 9 out of 10 cases").
  The passenger chooses between the two on the page while the program runs, and four analyses need
  an estimate.
- **Pattern.** The strategy is the interface `DelayEstimator` (`estimate(delays)`), with two concrete
  strategies: `MedianDelayEstimator` and `PercentileDelayEstimator` (nearest rank; 90 from
  `latemeter.analysis.percentile`). `RealisticScheduleService` is the context: it gets an estimator
  from its caller and only calls it. `StopController` is the client: it chooses the bean by the
  `mode=median|percentile` parameter.
- **Why it fits.** Only the rule changes; the grouping by trip, the minimum number of days and the
  status stay the same. Without the pattern every analysis would need an `if (mode == ...)`; with it a
  new rule, such as a trimmed mean, is one new class and one bean, and no service changes. The line
  statistics, the ranking and the heat map are given the median the same way.
- **Where.** [service/estimation/](src/main/java/com/latemeter/service/estimation/) (the interface and
  both strategies); the beans in [config/AnalysisConfig.java](src/main/java/com/latemeter/config/AnalysisConfig.java);
  the context [service/RealisticScheduleService.java](src/main/java/com/latemeter/service/RealisticScheduleService.java);
  the client [api/StopController.java](src/main/java/com/latemeter/api/StopController.java); also used by
  `DelayStatisticsService`, `LineRankingService` and `SegmentDelayService`.

### Adapter: the vehicle positions of ЦГМ in the project's model

- **Problem.** The vehicle positions come in ЦГМ's format: GTFS Realtime in Protocol Buffers, read
  with the classes of a library. If those classes reached the business logic, a change at ЦГМ or in
  the library would break the detection of arrivals. The demo needs a second source with an interface
  of its own: downloads recorded into files.
- **Pattern.** The target is `RealtimeFeed`: `fetch()` returns the model's `VehicleSnapshot`s.
  `GtfsRealtimeFeedAdapter` adapts `GtfsRealtimeClient` (the adaptee, which downloads the protobuf
  feed) and translates every vehicle; `RecordedFeed` adapts `RecordingReader` (the adaptee, which
  reads a recording) and returns the next recorded download at every call. The client is
  `ArrivalCollector`, which knows only `RealtimeFeed`.
- **Why it fits.** Two interfaces that the project cannot change, the library's and the recording's,
  must look like the one the collection expects. The collection and the detection, and their tests,
  are the same for live data and for the demo, and the protobuf classes never leave the data layer.
- **Where.** [data/feed/](src/main/java/com/latemeter/data/feed/): `RealtimeFeed`, `GtfsRealtimeFeedAdapter`,
  `GtfsRealtimeClient`, `RecordedFeed`, `RecordingReader`; the adapter is chosen in
  [config/CollectionConfig.java](src/main/java/com/latemeter/config/CollectionConfig.java) (live) and
  [config/DemoConfig.java](src/main/java/com/latemeter/config/DemoConfig.java) (the `demo` profile); the
  client is [service/ArrivalCollector.java](src/main/java/com/latemeter/service/ArrivalCollector.java).

The reasons behind these and other decisions are in [docs/DECISIONS.md](docs/DECISIONS.md).

## REST API

| Request | Answer |
|---|---|
| `GET /api/lines` | the tracked lines |
| `GET /api/lines/{type}/{number}/statistics` | delays by hour, e.g. `/api/lines/TRAM/20/statistics` |
| `GET /api/stops?query=...` | stops by code or part of the name, at most 20 |
| `GET /api/stops/{id}/timetable` | realistic timetable; `dayType=WEEKDAY\|WEEKEND`, `mode=median\|percentile`; `observations` of a row are days; `status` `OK` (3+ days), `FEW_DATA` (1–2, with a value) or `NOT_ENOUGH_DATA` (none); with none, `noData` says why if known: `FIRST_STOP`, `LAST_STOP`, `STOP_NOT_MEASURED` (no trip of the line measured here, this one just before and after), `MEASURED_ELSEWHERE` |
| `GET /api/stops/{id}/lines/{type}/{number}/history?time=08:30:00` | one trip at the stop day by day, with its estimate; same `dayType` and `mode` |
| `GET /api/ranking` | lines from the most to the least punctual |
| `GET /api/lines/{type}/{number}/segments` | heat map: one or two directions, each with its stops (with coordinates) and, for every pair of neighbouring stops, the median added delay for each hour 0–23; a segment across a stop with no arrival in the period, between two that have some, names it in `viaStopId` (otherwise `null`); `dayType` as above |
| `GET /api/lines/{type}/{number}/directions` | the same directions with their stops in route order, without delays, for choosing a stop; only `dayType` |

The statistics, the timetable, the history, the ranking and the heat map also take `from` and `to`
(e.g. `2026-12-21`); `/directions` takes only `dayType`. Without dates the last 28 days are used,
and without `dayType` the type of today's timetable: weekend when weekend trips run today, as on
24 and 25 December, otherwise by the day of the week. Delays are whole seconds, times are
`HH:MM:SS`. An estimate needs at least 3 arrivals, otherwise it is `NOT_ENOUGH_DATA`; only a
trip of the realistic timetable (and its history) gives a value from 1–2 days, as `FEW_DATA`.
The statistics, the ranking and the heat map also give `trips` (a trip on one service date) and
`days`, because one trip is observed at many stops. Errors
are codes, not sentences: `404 UNKNOWN_LINE`, `404 UNKNOWN_STOP`, `404 UNKNOWN_PATH` (a path under
`/api/` that does not exist), `400 INVALID_PARAMETER`, `400 INVALID_PERIOD`.

## Tests

```sh
./mvnw test                   # unit tests, no database
docker compose up -d postgres
./mvnw verify -Pit            # also the integration tests against PostgreSQL
```

Unit tests use in-memory repositories instead of a database or mocks; a shared contract test
checks that they behave like the JDBC ones. Integration tests use a separate schema,
`latemeter_it`.

## CI/CD

GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs on every push and pull
request (the third job only on a push to `main`):

1. **Build and test**: `./mvnw -B verify -Pit`, the unit and the integration tests, against a
   PostgreSQL 17 container started by the job with a random password.
2. **Build and push the image**, only if the tests passed: the `Dockerfile` is built every time; on a
   push to `main` the image is published to GitHub Container Registry with two tags, the commit SHA
   (unique, the one a deployment uses) and `latest`.

The job publishes with the `GITHUB_TOKEN` of the run (`packages: write` for this job only), so no
personal token is stored in the repository. The package is private, because the organization does
not allow public ones; to pull it, log in with a token that has `read:packages`:

```sh
docker login ghcr.io -u <GitHub user>
docker pull ghcr.io/tues-pbl-2026-2027/11a_victor_marinchev:latest
```

3. **Deploy to Kubernetes**, only after a push to `main` and the image job: a self-hosted runner on
   the Windows machine with the cluster (labels `self-hosted`, `latemeter-k8s`; Windows PowerShell 5.1)
   writes `k8s/secret.env` from the secret `K8S_DB_PASSWORD` of the environment `k8s-local`, sets
   `newTag` and the annotation `kubernetes.io/change-cause` in its own checkout of
   `k8s/kustomization.yaml` to the commit SHA, runs `kubectl --context docker-desktop apply -k k8s`,
   waits for the rollout of `latemeter-web` and `latemeter-collector`, lists the pods and deletes the
   password file. `K8S_DB_PASSWORD` must be the password the cluster's database was created with.
   `kubectl -n latemeter rollout history deployment/latemeter-web` then names the commit of every
   revision. A manual `kubectl apply -k k8s` from the repository goes back to `latest`, with the change
   cause "kubectl apply -k k8s by hand, image latest".

The workflow passes [actionlint](https://github.com/rhysd/actionlint) (with shellcheck);
[.github/actionlint.yaml](.github/actionlint.yaml) names the label of the self-hosted runner.

Setting it up once: the runner from Settings → Actions → Runners → New self-hosted runner, in
`C:\actions-runner`, with the label `latemeter-k8s`, started with `run.cmd` as the user whose
kubeconfig has the context `docker-desktop`; the environment `k8s-local` (Settings → Environments),
limited to `main`, with the secret `K8S_DB_PASSWORD`; and Settings → Actions → General → "Require
approval for all external contributors", so that no stranger's pull request runs a workflow before
someone looks at it (the deploy job never runs for pull requests anyway).

## Limitations

- **No delays on days with a special timetable**: a service with fewer than 5 dates, such as
  1 January or the buses and trams on 29–31 December, is not imported, so the arrivals of its
  trips are not recorded. Regular services have dozens of dates.
- **No delays for the first and the last stop of a trip**: the published data does not show
  when a vehicle reaches them.
- **The moment of arrival is known to about 15 seconds**, the interval between two downloads.
- **No delays at a stop where vehicles stop sending their position for more than a minute**,
  such as НДК (1139) on trolleybuses 5 and 7: arrivals there are not guessed. Its realistic
  timetable stays "no data"; the heat map crosses it with one segment between its neighbours.

## Data and licenses

- Timetable and vehicle positions: **Sofia Urban Mobility Centre (ЦГМ)**,
  [gtfs.sofiatraffic.bg](https://gtfs.sofiatraffic.bg), licensed under
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The demo recording in
  `src/main/resources/demo/` is a reduced extract of this data.
- Charts: [Chart.js](https://www.chartjs.org) 4.6.3, MIT license, included in
  `src/main/resources/static/vendor/` with its license file.
- Map: [Leaflet](https://leafletjs.com) 1.9.4, BSD-2-Clause license, included in
  `src/main/resources/static/vendor/` with its license file.
- Map tiles (the streets): © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright),
  loaded from the OpenStreetMap tile server while the page is online.
