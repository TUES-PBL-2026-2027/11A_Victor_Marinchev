package com.latemeter.service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
import com.latemeter.model.VehicleType;

/**
 * Lines, trips and observed arrivals in memory for the analysis tests. Arrivals are given
 * as clock times, so that every delay in a test can be checked by hand.
 */
public final class AnalysisFixture {

	public static final LocalDate MON = LocalDate.of(2026, 12, 14);
	public static final LocalDate TUE = MON.plusDays(1);
	public static final LocalDate WED = MON.plusDays(2);
	public static final LocalDate FRI = MON.plusDays(4);
	public static final LocalDate SAT = MON.plusDays(5);
	public static final LocalDate SUN = MON.plusDays(6);

	public static final LineKey TRAM_5 = new LineKey("5", VehicleType.TRAM);
	public static final LineKey TROLLEYBUS_5 = new LineKey("5", VehicleType.TROLLEYBUS);
	public static final LineKey BUS_604 = new LineKey("604", VehicleType.BUS);
	public static final LineKey TRAM_11 = new LineKey("11", VehicleType.TRAM);

	public final InMemoryDatabase db = new InMemoryDatabase();
	public final InMemoryRouteRepository routes = new InMemoryRouteRepository(db);
	public final InMemoryStopRepository stops = new InMemoryStopRepository(db);
	public final InMemoryTripRepository trips = new InMemoryTripRepository(db);
	public final InMemoryStopTimeRepository stopTimes = new InMemoryStopTimeRepository(db);
	public final InMemoryArrivalObservationRepository observations = new InMemoryArrivalObservationRepository(db);

	/** The stop of every trip, unless a test adds another one. */
	public final Stop stop = stop("НДК");

	private final List<Trip> created = new ArrayList<>();

	public Stop stop(String name) {
		return stops.upsert(new Stop(null, name, null, name, 42.7, 23.3));
	}

	/** A trip that is at the fixture's stop at the scheduled time, as its stop sequence 1. */
	public Trip trip(LineKey line, DayType dayType, String scheduled) {
		return trip(line, dayType, stop, scheduled);
	}

	public Trip trip(LineKey line, DayType dayType, Stop at, String scheduled) {
		return trip(line, dayType, List.of(at), scheduled);
	}

	/** A trip along the given stops, as stop sequences 1, 2, 3, ... at the given scheduled times. */
	public Trip trip(LineKey line, DayType dayType, List<Stop> along, String... scheduled) {
		Route route = routes.upsert(new Route(null, line.type() + "-" + line.number(), line.number(), line.type()));
		Trip trip = trips.upsert(new Trip(null, "T" + (created.size() + 1), route.id(), dayType, "Център", true));
		List<StopTime> times = new ArrayList<>();
		for (int i = 0; i < along.size(); i++) {
			times.add(new StopTime(trip.id(), i + 1, along.get(i).id(), ServiceTime.parse(scheduled[i])));
		}
		stopTimes.upsertAll(times);
		created.add(trip);
		return trip;
	}

	/** The trip leaves the timetable, as after a re-import; its observations stay. */
	public void deactivate(Trip trip) {
		Set<String> keep = created.stream()
				.map(Trip::gtfsTripId)
				.filter(id -> !id.equals(trip.gtfsTripId()))
				.collect(Collectors.toSet());
		trips.deactivateAllExcept(keep);
	}

	/**
	 * @param clock the moment as a time of the service date, e.g. "08:12:30", or "25:13:00"
	 *              for 01:13 on the next calendar day
	 */
	public void arrived(Trip trip, LocalDate serviceDate, String clock) {
		arrived(trip, 1, serviceDate, clock);
	}

	public void arrived(Trip trip, int stopSequence, LocalDate serviceDate, String clock) {
		StopTime stopTime = stopTimes.findByTrips(Set.of(trip.id())).stream()
				.filter(time -> time.stopSequence() == stopSequence).findFirst().orElseThrow();
		observations.save(new ArrivalObservation(null, trip.id(), stopSequence, serviceDate,
				stopTime.scheduledArrival(), ServiceTime.parse(clock).toInstant(serviceDate)));
	}

	public static Duration min(double minutes) {
		return Duration.ofSeconds(Math.round(minutes * 60));
	}

	public static DelayEstimate ok(int observations, Duration delay) {
		return new DelayEstimate(EstimateStatus.OK, observations, delay);
	}

	public static DelayEstimate few(int observations, Duration delay) {
		return new DelayEstimate(EstimateStatus.FEW_DATA, observations, delay);
	}

	public static DelayEstimate notEnough(int observations) {
		return new DelayEstimate(EstimateStatus.NOT_ENOUGH_DATA, observations, null);
	}
}
