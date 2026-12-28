# LateMeter – defence script

A plan for the defence: the live demo of the deployment (ВОТ), the demo of the analyses, and short
answers to the likely questions. Commands are for PowerShell on the Windows machine with the cluster.
How each part is built is in [README.md](../README.md), why in [DECISIONS.md](DECISIONS.md).

## Which data to show

Special timetables run from 29 December to 1 January (fewer than 5 dates, see the limitations in the
README), so the cluster records no delays of buses and trams on those days, and its database has
data only since 28 December. Therefore:

- **The analyses (the four tabs) are always shown with the demo profile** on http://localhost:8081:
  the recorded week of 21–28 December, the same on any day of the defence.
- **Kubernetes (http://localhost:30080) is shown only for the ВОТ part:** the deployment, the pods,
  the logs, the settings and the persistence of the database, not the numbers.

## Before the defence (on the day, 30 minutes ahead)

1. Docker Desktop runs, Kubernetes is on, and **no update of Docker Desktop is installed on the day**
   (an update can restart or reset the cluster).
2. `kubectl config current-context` is `docker-desktop`; `kubectl -n latemeter get pods` shows two
   `latemeter-web`, one `latemeter-collector` and `postgres-0`, all `Running` and `1/1`.
3. The runner runs (`C:\actions-runner\run.cmd`, "Listening for Jobs") and is **Idle** under
   Settings → Actions → Runners.
4. The personal access token behind the Secret `ghcr-pull` has not expired (otherwise the new pods stay
   in `ImagePullBackOff`; the old ones keep serving). In doubt: create it again as in the README.
5. The last run in the Actions tab is green; note how long it took, to say how long to wait.
6. The demo: `docker compose up -d postgres`, then
   `java -jar target/latemeter-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8081`,
   started at least 3 minutes ahead; ready when the log says `Demo ready in … s`.
7. Open the windows: the browser with http://localhost:30080, http://localhost:8081 and the Actions
   tab; two PowerShell windows; the editor with `src/main/resources/static/i18n.js`.

## Part 1: from git push to the new version on Kubernetes (ВОТ)

The pipeline takes a few minutes. Push first, then use the wait for steps 3–6.

### 1. A visible change in the page

In `src/main/resources/static/i18n.js` change `header.tagline` in both dictionaries (Bulgarian and
English), e.g. add "(version 2)". The text is under the title of every tab.

```powershell
git commit -am "Change the tagline for the defence"
git push
```

### 2. The pipeline

In the Actions tab, the run "CI/CD" of this commit, one job after the other:

1. **Build and test** (GitHub's runner): Java 21, a PostgreSQL 17 container of the job with a random
   password, `./mvnw -B verify -Pit`, so the unit and the integration tests.
2. **Build and push the image**: the multi-stage Dockerfile, pushed to GHCR as
   `ghcr.io/tues-pbl-2026-2027/11a_victor_marinchev:<commit SHA>` and `:latest`. Only after the tests.
3. **Deploy to Kubernetes** (the self-hosted runner on this machine): the password from the
   environment `k8s-local` into `k8s/secret.env`, the image tag and the change cause set to the SHA,
   `kubectl apply -k k8s`, wait for both rollouts, list the pods, delete the password file.

### 3. What runs now (while the tests run)

```powershell
kubectl -n latemeter get all
kubectl -n latemeter get pv,pvc,configmap,secret
```

Show: 2 Deployments, the StatefulSet `postgres`, the Services (`postgres` ClusterIP,
`latemeter-web` NodePort 30080), the PV `latemeter-postgres` and the claim `postgres-data` (Bound).

### 4. The logs

```powershell
kubectl -n latemeter logs deploy/latemeter-collector --tail=20
kubectl -n latemeter logs deploy/latemeter-web | Select-String "Collection is off", "Timetable import"
```

The collector writes `Collection: … downloads (… failed rounds), … vehicle positions …, … arrivals
recorded, …` every 5 minutes; the web pods say once `Collection is off (latemeter.collection.enabled=false)`
and only serve the page and the API. Every pod logs `Timetable import finished: …` at startup.

### 5. The settings, without the password

```powershell
kubectl -n latemeter exec deploy/latemeter-web -- printenv POSTGRES_HOST POSTGRES_DB POSTGRES_USER LATEMETER_COLLECTION_ENABLED
kubectl -n latemeter get configmap latemeter-config -o yaml
kubectl -n latemeter describe pod -l app.kubernetes.io/component=web
kubectl -n latemeter get secret latemeter-db
```

`describe` shows `POSTGRES_PASSWORD: <set to the key 'POSTGRES_PASSWORD' in secret 'latemeter-db'>`,
the probes, the init container and the image with its SHA tag. `get secret` shows only its type and
that it has 1 key. **Never** `env` without names, `printenv` without names or `get secret -o yaml`:
they would show the password (the Secret is only base64).

### 6. The Rolling Update (when the deploy job starts)

Window 1:

```powershell
kubectl -n latemeter get pods -w
```

Window 2, to show that the page answers all the time:

```powershell
while ($true) { try { (Invoke-WebRequest http://localhost:30080/api/lines -UseBasicParsing).StatusCode } catch { 'DOWN' }; Start-Sleep 1 }
```

What happens: one new web pod starts (`maxSurge: 1`), becomes ready only after its timetable import,
then one old one stops (`maxUnavailable: 0`, a 5-second `preStop` so that the Service stops sending it
requests first); then the second one. The collector is replaced after them with `Recreate`: the old
one stops first, so there are never two collectors. Window 2 prints only 200.

Then:

```powershell
kubectl -n latemeter get deploy latemeter-web -o jsonpath='{.spec.template.spec.containers[0].image}'
git rev-parse HEAD
kubectl -n latemeter rollout history deployment/latemeter-web
```

The image tag is the SHA of the pushed commit, and the history names `commit <SHA>` as the change
cause of the new revision. Refresh http://localhost:30080 (Ctrl+F5): the new tagline.

### 7. Persistence of the database

```powershell
kubectl -n latemeter exec postgres-0 -- psql -U latemeter -d latemeter -c "select count(*), min(service_date), max(actual_arrival) from arrival_observations"
kubectl -n latemeter delete pod postgres-0
kubectl -n latemeter get pods -w
kubectl -n latemeter wait --for=condition=Ready pod/postgres-0 --timeout=120s
kubectl -n latemeter exec postgres-0 -- psql -U latemeter -d latemeter -c "select count(*), min(service_date), max(actual_arrival) from arrival_observations"
```

The StatefulSet makes a new `postgres-0` with the same claim, so the same PV (`hostPath`, `Retain`):
the first date and the arrivals are still there, and the count is the same or larger (the collector
keeps adding). While the database is away, the collector may log `Collection round failed, the next
one will try again`; the applications reconnect by themselves. Locally `psql` needs no password inside
the container.

### 8. Going back: rollout undo

```powershell
kubectl -n latemeter rollout undo deployment/latemeter-web
kubectl -n latemeter rollout status deployment/latemeter-web
kubectl -n latemeter rollout history deployment/latemeter-web
```

The web pods run the previous image again (Rolling Update the other way); the history shows the
previous commit as the newest revision. The old tagline is back on the page. This is the quick fix of a
bad version; the lasting one is `git revert` + push, because the next deploy applies `main` again. To
end the demo with the new version: `kubectl -n latemeter rollout undo deployment/latemeter-web` once
more (back to the revision before).

## Part 2: the analyses (demo profile, http://localhost:8081)

"Today" is 28 December, a weekend by its timetable; the period is the last 28 days.

1. **Line by hour**: tram 20, weekdays and weekends as two lines, the gaps where an hour has under 3
   arrivals, pointing at an hour shows how many arrivals, trips and days it rests on.
2. **Realistic timetable**: search "1806" (or a part of its name); `#stop/204` in the address. All 169
   weekend trips have an estimate; switch to 90% (the percentile from `application.yml`). A row of
   trolleybus 5 opens its five weekend days as bars with the dashed estimate. Weekdays: trips before
   about 12:30 are grey "few data" (only 2 weekdays).
3. **The limits**: stop НДК (1139) on trolleybuses 5 and 7 says "no position here" (the vehicles are
   silent for about 100 seconds): its trips say "not measured here – vehicles send no position", not "no data".
4. **Ranking**: all nine lines, the typical delay without its sign, trips and days next to it.
5. **Delay map**: trolleybus 5, the slider through the hours, the stretch "via НДК – not measured
   there", grey first and last stretches; the street colours switch.
6. **БГ/EN** switch, then an error of the API:
   http://localhost:8081/api/stops/999999/timetable → `404` with `UNKNOWN_STOP`, a code and not a
   sentence; the page translates the codes.

## Possible questions

### The application (three layers)

- **What are the layers?** `api` (REST controllers) and `scheduler` (timers, import at startup, demo
  replay) call `service` (import, collection, analyses), which calls `data` (JDBC repositories, the
  GTFS and GTFS Realtime clients). `model` (records) is used by all; `config` makes the beans. No layer
  calls the one above it, so the services are tested with in-memory repositories.
- **How is the database built?** Five tables: routes, stops, trips, stop_times, arrival_observations,
  created by Flyway (`V1__init.sql`). Internal numeric keys, GTFS ids as unique columns. An observation
  points only to its stop time (third normal form). `UNIQUE (trip_id, stop_sequence, service_date)`
  keeps the first arrival of a trip at a stop per day.
- **Why are trips never deleted?** Old observations point to them (`ON DELETE RESTRICT`); a trip no
  longer in the timetable becomes `active = false`.
- **Where is the delay computed?** Only in `ArrivalObservation.delay()`: actual arrival minus the
  scheduled time of the service date (the GTFS rule "noon minus 12 hours", so 25:10 and the change of
  summer time are right). Never in SQL; the median and the percentile are in Java too.
- **How is an arrival detected?** The feed gives each vehicle's next stop. The arrival at stop N is
  the first snapshot in which it changes from N to N+1 (about 30 m before the stop), at the vehicle's
  own timestamp, only if the change was seen within 60 s. Rejected: `STOPPED_AT` (ЦГМ never sends it)
  and the distance to the stop, which is less regular than the change of the next stop.
- **Why the estimate by trip and not by hour?** A passenger waits for a particular trip; trips of the
  same hour differ. With 1–2 days the value is shown but marked "few data".
- **Why Spring JDBC and not JPA?** The queries are few and plain; JdbcClient shows the SQL as it is.
- **How are the tests built without Mockito?** In-memory repositories; `RepositoryContract` runs the
  same tests on them and on the JDBC ones, so both behave alike. Integration tests (`-Pit`) use a real
  PostgreSQL in the schema `latemeter_it`.
- **Strategy:** `DelayEstimator` with `MedianDelayEstimator` and `PercentileDelayEstimator`; the
  services are the context, `StopController` the client that picks one by `mode`. A new estimate is a
  new class, no `if` in four services.
- **Adapter:** `RealtimeFeed` is what the collection needs; `GtfsRealtimeFeedAdapter` adapts the
  protobuf client of ЦГМ, `RecordedFeed` the recording of the demo. The collection is the same for live
  data and the demo, and protobuf never leaves the data layer.

### Docker

- **Containers:** the application and PostgreSQL (`postgres:17`, the official image) separately.
- **Dockerfile:** two stages, `eclipse-temurin:21-jdk-noble` builds with the Maven Wrapper,
  `eclipse-temurin:21-jre-noble` runs only the JAR as user 10001 (not root), with a `HEALTHCHECK` on the
  Actuator. `.dockerignore` lets in only `mvnw`, `pom.xml`, the wrapper and `src/main` (not `.git`,
  `.env`, `target/`, the tests or the 12 MB demo recording).
- **Compose:** `compose.yaml` with the network `backend` and the volume `latemeter-data` for the
  database. The file is `compose.yaml` because that is the name Docker Compose v2 prefers; it works
  exactly like `docker-compose.yml`.

### Kubernetes

- **Why a StatefulSet for PostgreSQL?** A stable name (`postgres-0`) and a disk that belongs to it.
  An explicit PV (`hostPath`, `Retain`, class `manual`) and a PVC bound to it, so they can be shown and
  deleting the claim does not delete the data.
- **Why two Deployments of one image?** The web pods (2, RollingUpdate) serve and can be replaced one by
  one; exactly one collector (`Recreate`), so the feed is not downloaded twice. Rejected: leader
  election (much more code for the same result).
- **How does the application find the database?** The ClusterIP Service `postgres`, by the cluster's
  DNS; `POSTGRES_HOST` comes from the ConfigMap. An init container waits with `pg_isready`.
- **Where is the password?** In no file of the repository. `k8s/secret.env` is ignored by Git; the
  kustomization's `secretGenerator` makes the Secret `latemeter-db`; every `POSTGRES_PASSWORD` is a
  `secretKeyRef`. In CI it comes from the secret of the environment `k8s-local`, which accepts only
  `main`. Honestly: a Secret is base64, not encrypted; access to the namespace is access to it.
- **Probes:** startup and liveness on `/actuator/health/liveness`; readiness on
  `/actuator/health/readiness`, which is up only after the timetable import, so a pod gets requests
  only when it can answer them.
- **What if a new version is broken?** Its pods never become ready, the old ones stay
  (`maxUnavailable: 0`), `rollout status` stops after 300 s and the deploy job fails. Then `rollout
  undo` or `git revert`. A missing image: `ImagePullBackOff`, the same.

### CI/CD

- **Triggers:** every push and pull request runs the tests and builds the image; only a push to `main`
  publishes and deploys. Pull requests never run on this machine.
- **Why the SHA as the tag?** Every image says exactly which commit it is; `latest` would not change
  the Deployment, so Kubernetes would not roll out anything, and an undo would not know where to go.
- **Why a self-hosted runner?** GitHub's runners cannot reach the cluster on this laptop; the runner
  here asks GitHub for jobs, so no port is opened to the internet.
- **Why is the package private?** The organization does not allow public packages; the pods pull with
  the Secret `ghcr-pull` (a token with only `read:packages`), made by hand, never in the repository.

## What I would improve

- **A runner with less power (RBAC).** The runner runs as my Windows user, whose kubeconfig is the
  cluster's admin. Better: a ServiceAccount `deployer` with a Role and a RoleBinding only in the
  namespace `latemeter`, and a kubeconfig with its token for the runner. The Namespace and the PV are
  cluster-scoped, so they need either a small ClusterRole limited by `resourceNames` or to be applied
  once by an administrator. Real protection also needs a separate Windows user for the runner, because
  any job can read the files of the user it runs as. About 2–3 hours; left for after the defence, so
  as not to risk the deployment before it.
- **Monitoring:** Prometheus metrics from the Actuator and an alert when the collector stops storing
  arrivals.
- **Backups** of the database (`pg_dump` as a CronJob) instead of only the PV.
- **Special timetables:** measure them as well, with their own day type, instead of leaving out
  29 December to 1 January.

## If something goes wrong

- **The pipeline is slow or GitHub is down:** show the last green run and its deploy log, and do the
  Rolling Update with `kubectl -n latemeter rollout restart deployment/latemeter-web`.
- **The runner does not take the job:** start `C:\actions-runner\run.cmd`; the job waits for it.
- **No internet:** the cluster cannot pull a new image, but the running pods keep serving; everything
  about the analyses is in the demo profile, which needs no internet (the map without its streets).
