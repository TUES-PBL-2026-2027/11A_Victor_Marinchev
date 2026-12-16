-- LateMeter: начална схема на базата (Flyway миграция V1)

CREATE TABLE routes (
    id             integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gtfs_route_id  varchar(64) NOT NULL UNIQUE,
    -- Не е уникален: трамвай 1 и тролейбус 1 имат еднакъв номер.
    short_name     varchar(16) NOT NULL,
    vehicle_type   varchar(16) NOT NULL
        CHECK (vehicle_type IN ('BUS', 'TROLLEYBUS', 'TRAM', 'METRO'))
);

CREATE TABLE stops (
    id            integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gtfs_stop_id  varchar(64)  NOT NULL UNIQUE,
    code          varchar(16),
    name          varchar(128) NOT NULL,
    latitude      numeric(9,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude     numeric(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TABLE trips (
    id            integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gtfs_trip_id  varchar(64) NOT NULL UNIQUE,
    route_id      integer     NOT NULL REFERENCES routes (id),
    day_type      varchar(8)  NOT NULL
        CHECK (day_type IN ('WEEKDAY', 'WEEKEND')),
    headsign      varchar(128),
    -- Курс, който липсва в новото разписание, става неактивен, а не се
    -- трие: старите наблюдения сочат към него.
    active        boolean     NOT NULL DEFAULT true
);

CREATE TABLE stop_times (
    trip_id                integer NOT NULL
        REFERENCES trips (id) ON DELETE RESTRICT,
    stop_sequence          integer NOT NULL CHECK (stop_sequence >= 0),
    stop_id                integer NOT NULL REFERENCES stops (id),
    -- Секунди от полунощ: GTFS позволява часове след 24:00 (напр. 25:10:00).
    scheduled_arrival_sec  integer NOT NULL
        CHECK (scheduled_arrival_sec BETWEEN 0 AND 172799),
    PRIMARY KEY (trip_id, stop_sequence)
);

CREATE TABLE arrival_observations (
    id              bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trip_id         integer     NOT NULL,
    stop_sequence   integer     NOT NULL,
    service_date    date        NOT NULL,
    actual_arrival  timestamptz NOT NULL,
    FOREIGN KEY (trip_id, stop_sequence)
        REFERENCES stop_times (trip_id, stop_sequence) ON DELETE RESTRICT,
    -- Един курс стига до една спирка най-много веднъж на ден.
    UNIQUE (trip_id, stop_sequence, service_date)
);

CREATE INDEX idx_trips_route_id      ON trips (route_id);
CREATE INDEX idx_stop_times_stop_id  ON stop_times (stop_id);
CREATE INDEX idx_observations_date   ON arrival_observations (service_date);
