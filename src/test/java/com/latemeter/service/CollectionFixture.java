package com.latemeter.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.latemeter.data.feed.RealtimeFeed;
import com.latemeter.data.repository.inmemory.InMemoryArrivalObservationRepository;
import com.latemeter.data.repository.inmemory.InMemoryDatabase;
import com.latemeter.data.repository.inmemory.InMemoryRouteRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopTimeRepository;
import com.latemeter.data.repository.inmemory.InMemoryTripRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleSnapshot;
import com.latemeter.model.VehicleType;

/** A small timetable of tram 5 in memory, and the snapshots of its vehicles. */
public final class CollectionFixture {

	public static final LocalDate DAY = LocalDate.of(2026, 12, 17);
	public static final String TRAM_5 = "TM5";

	private static final LineKey TRACKED_LINE = new LineKey("5", VehicleType.TRAM);

	private final InMemoryDatabase db = new InMemoryDatabase();
	private final InMemoryRouteRepository routes = new InMemoryRouteRepository(db);
	private final InMemoryStopRepository stops = new InMemoryStopRepository(db);
	private final InMemoryTripRepository trips = new InMemoryTripRepository(db);
	private final InMemoryStopTimeRepository stopTimes = new InMemoryStopTimeRepository(db);

	public final InMemoryArrivalObservationRepository observations = new InMemoryArrivalObservationRepository(db);
	public final ArrivalDetector detector = new ArrivalDetector(List.of(TRACKED_LINE), routes, trips, stopTimes,
			stops);

	/** @param visits stop and time, e.g. "B 08:05:00"; the stop sequences are 10, 20, 30... */
	public CollectionFixture addTrip(String gtfsTripId, String... visits) {
		return addTrip(gtfsTripId, true, visits);
	}

	public CollectionFixture addTrip(String gtfsTripId, boolean active, String... visits) {
		Route route = routes.upsert(new Route(null, TRAM_5, TRACKED_LINE.number(), TRACKED_LINE.type()));
		Trip trip = trips.upsert(new Trip(null, gtfsTripId, route.id(), DayType.WEEKDAY, null, active));
		List<StopTime> times = new ArrayList<>();
		for (String visit : visits) {
			String[] parts = visit.split(" ");
			Stop stop = stops.upsert(new Stop(null, parts[0], null, parts[0], 42.7, 23.3));
			times.add(new StopTime(trip.id(), (times.size() + 1) * 10, stop.id(), ServiceTime.parse(parts[1])));
		}
		stopTimes.upsertAll(times);
		return this;
	}

	/** A collector of this timetable that does not record for the demo. */
	public ArrivalCollector collector(RealtimeFeed feed) {
		return collector(feed, detector);
	}

	public ArrivalCollector collector(RealtimeFeed feed, ArrivalDetector detector) {
		return new ArrivalCollector(feed, detector, observations, Optional.empty());
	}

	/** As after a restart: no vehicles in memory, the same database. */
	public ArrivalDetector restartedDetector() {
		return new ArrivalDetector(List.of(TRACKED_LINE), routes, trips, stopTimes, stops);
	}

	public List<ArrivalObservation> stored() {
		return observations.findByLine(TRACKED_LINE, DAY.minusDays(7), DAY.plusDays(7));
	}

	/** @param time the moment on DAY, e.g. "08:05:10"; can be past 24:00 */
	public static VehicleSnapshot heading(String gtfsTripId, String stop, String time) {
		return heading(gtfsTripId, stop, time, null);
	}

	public static VehicleSnapshot heading(String gtfsTripId, String stop, String time, LocalDate startDate) {
		return new VehicleSnapshot(gtfsTripId, TRAM_5, stop, startDate, at(time));
	}

	public static Instant at(String time) {
		return ServiceTime.parse(time).toInstant(DAY);
	}
}
