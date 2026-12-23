package com.latemeter.data.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.ScheduledVisit;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;

/**
 * What the repositories promise, whatever the implementation. The same tests run
 * against the in-memory versions (InMemoryRepositoriesTest, with ./mvnw test) and
 * against PostgreSQL (JdbcRepositoriesIT, with ./mvnw verify -Pit), which proves
 * that the in-memory versions behave like the real ones.
 */
public abstract class RepositoryContract {

	// public: subclasses in other packages must be able to call the constructor.
	public record Repositories(RouteRepository routes, StopRepository stops, TripRepository trips,
			StopTimeRepository stopTimes, ArrivalObservationRepository observations) {
	}

	/** Must return new repositories over empty data. */
	protected abstract Repositories createRepositories();

	protected static final LocalDate SERVICE_DATE = LocalDate.of(2026, 12, 15); // Tuesday
	protected static final LineKey TRAM_5 = new LineKey("5", VehicleType.TRAM);

	protected Repositories repos;

	@BeforeEach
	void createEmptyRepositories() {
		repos = createRepositories();
	}

	@Test
	void savesAndReadsLineTripStopTimeAndObservation() {
		Fixture f = fixture();

		boolean inserted = repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 12)));

		assertTrue(inserted);
		List<ArrivalObservation> found = repos.observations().findByLine(TRAM_5, SERVICE_DATE, SERVICE_DATE);
		assertEquals(1, found.size());
		ArrivalObservation o = found.get(0);
		assertNotNull(o.id());
		assertEquals(f.trip().id(), o.tripId());
		assertEquals(0, o.stopSequence());
		assertEquals(SERVICE_DATE, o.serviceDate());
		assertEquals(ServiceTime.parse("25:10:00"), o.scheduledArrival());
		assertEquals(sofia(16, 1, 12), o.actualArrival());
		// The delay comes only from delay(): 25:10 on 15 Dec is 01:10 on 16 Dec.
		assertEquals(Duration.ofMinutes(2), o.delay());
		assertEquals(found, repos.observations().findByStop(f.stop().id(), SERVICE_DATE, SERVICE_DATE));
	}

	@Test
	void duplicateObservationIsSkippedAndFirstOneKept() {
		Fixture f = fixture();
		repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 12)));

		boolean inserted = repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 15)));

		assertFalse(inserted);
		List<ArrivalObservation> found = repos.observations().findByLine(TRAM_5, SERVICE_DATE, SERVICE_DATE);
		assertEquals(1, found.size());
		assertEquals(sofia(16, 1, 12), found.get(0).actualArrival());
	}

	@Test
	void sameTripAndStopOnAnotherDayIsNotADuplicate() {
		Fixture f = fixture();
		repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 12)));

		boolean inserted = repos.observations().save(new ArrivalObservation(null, f.trip().id(), 0,
				SERVICE_DATE.plusDays(1), ServiceTime.parse("25:10:00"), sofia(17, 1, 11)));

		assertTrue(inserted);
		assertEquals(2, repos.observations().findByLine(TRAM_5, SERVICE_DATE, SERVICE_DATE.plusDays(1)).size());
	}

	@Test
	void scheduledTimeIsAlwaysReadFromStopTimes() {
		Fixture f = fixture();
		// The scheduled time passed here is wrong on purpose; it is not stored.
		repos.observations().save(new ArrivalObservation(null, f.trip().id(), 0, SERVICE_DATE,
				ServiceTime.parse("08:00:00"), sofia(16, 1, 12)));

		ArrivalObservation o = repos.observations().findByLine(TRAM_5, SERVICE_DATE, SERVICE_DATE).get(0);

		assertEquals(ServiceTime.parse("25:10:00"), o.scheduledArrival());
	}

	@Test
	void observationOfUnknownStopTimeIsRejected() {
		Fixture f = fixture();

		assertThrows(DataIntegrityViolationException.class,
				() -> repos.observations().save(observation(f.trip(), 99, sofia(16, 1, 12))));
	}

	@Test
	void lineIsNumberAndVehicleType() {
		Fixture f = fixture();
		Route trolleybus5 = repos.routes().upsert(new Route(null, "TB5", "5", VehicleType.TROLLEYBUS));
		Trip trolleybusTrip = repos.trips()
				.upsert(new Trip(null, "TB5-1", trolleybus5.id(), DayType.WEEKDAY, "Център", true));
		repos.stopTimes().upsertAll(
				List.of(new StopTime(trolleybusTrip.id(), 0, f.stop().id(), ServiceTime.parse("08:00:00"))));
		repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 12)));
		repos.observations().save(new ArrivalObservation(null, trolleybusTrip.id(), 0, SERVICE_DATE,
				ServiceTime.parse("08:00:00"), sofia(15, 8, 1)));

		List<ArrivalObservation> tram = repos.observations().findByLine(TRAM_5, SERVICE_DATE, SERVICE_DATE);

		assertEquals(1, tram.size());
		assertEquals(f.trip().id(), tram.get(0).tripId());
		assertEquals(2, repos.observations().findByStop(f.stop().id(), SERVICE_DATE, SERVICE_DATE).size());
	}

	@Test
	void periodIncludesBothEndsAndNothingOutside() {
		Fixture f = fixture();
		for (int day = 0; day < 4; day++) {
			LocalDate date = SERVICE_DATE.plusDays(day);
			repos.observations().save(new ArrivalObservation(null, f.trip().id(), 0, date,
					ServiceTime.parse("25:10:00"), ServiceTime.parse("25:11:00").toInstant(date)));
		}

		List<ArrivalObservation> found = repos.observations()
				.findByLine(TRAM_5, SERVICE_DATE.plusDays(1), SERVICE_DATE.plusDays(2));

		assertEquals(List.of(SERVICE_DATE.plusDays(1), SERVICE_DATE.plusDays(2)),
				found.stream().map(ArrivalObservation::serviceDate).toList());
		assertEquals(List.of(), repos.observations().findByStop(f.stop().id() + 1000, SERVICE_DATE, SERVICE_DATE));
	}

	@Test
	void observationsOfTripsAreFoundAtEveryStopInThePeriod() {
		Fixture f = fixture();
		Stop next = repos.stops().upsert(new Stop(null, "S2", "0002", "Орлов мост", 42.69, 23.33));
		repos.stopTimes().upsertAll(List.of(new StopTime(f.trip().id(), 1, next.id(), ServiceTime.parse("25:15:00"))));
		Trip other = trip("T2", f.route(), DayType.WEEKDAY, true);
		repos.stopTimes().upsertAll(List.of(new StopTime(other.id(), 0, f.stop().id(), ServiceTime.parse("08:00:00"))));
		repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 12)));
		repos.observations().save(observation(f.trip(), 1, sofia(16, 1, 16)));
		repos.observations().save(new ArrivalObservation(null, f.trip().id(), 0, SERVICE_DATE.plusDays(1),
				ServiceTime.parse("25:10:00"), sofia(17, 1, 11)));
		repos.observations().save(new ArrivalObservation(null, other.id(), 0, SERVICE_DATE,
				ServiceTime.parse("08:00:00"), sofia(15, 8, 1)));

		List<ArrivalObservation> found = repos.observations().findByTrips(Set.of(f.trip().id()), SERVICE_DATE,
				SERVICE_DATE);

		assertEquals(List.of(0, 1), found.stream().map(ArrivalObservation::stopSequence).toList());
		assertEquals(ServiceTime.parse("25:15:00"), found.get(1).scheduledArrival());
		assertEquals(4, repos.observations()
				.findByTrips(Set.of(f.trip().id(), other.id()), SERVICE_DATE, SERVICE_DATE.plusDays(1)).size());
		assertEquals(List.of(), repos.observations().findByTrips(Set.of(), SERVICE_DATE, SERVICE_DATE));
	}

	@Test
	void upsertKeepsIdAndUpdatesFields() {
		Stop first = repos.stops().upsert(new Stop(null, "S1", "0001", "НДК", 42.684512, 23.318611));

		Stop second = repos.stops().upsert(new Stop(null, "S1", "0001", "НДК 2", 42.684513, 23.318612));

		assertEquals(first.id(), second.id());
		assertEquals(List.of(second), repos.stops().findByCode("0001"));
		assertEquals(List.of(), repos.stops().findByCode("9999"));

		Route route = repos.routes().upsert(new Route(null, "TM5", "5", VehicleType.TRAM));
		assertEquals(route.id(), repos.routes().upsert(new Route(null, "TM5", "5", VehicleType.TRAM)).id());
	}

	@Test
	void allLinesAreFoundWithTheirKeys() {
		assertEquals(List.of(), repos.routes().findAll());
		Route tram = repos.routes().upsert(new Route(null, "TM5", "5", VehicleType.TRAM));
		Route bus = repos.routes().upsert(new Route(null, "A91", "604", VehicleType.BUS));
		repos.routes().upsert(tram);

		assertEquals(List.of(tram, bus), repos.routes().findAll());
	}

	@Test
	void stopsAreFoundByIds() {
		Stop first = repos.stops().upsert(new Stop(null, "S1", "0001", "НДК", 42.684512, 23.318611));
		Stop second = repos.stops().upsert(new Stop(null, "S2", null, "Княжево", 42.661111, 23.242222));
		repos.stops().upsert(new Stop(null, "S3", "0003", "Център", 42.697222, 23.321111));

		assertEquals(List.of(first, second),
				repos.stops().findByIds(Set.of(second.id(), first.id(), first.id() + 1000)));
		assertEquals(List.of(), repos.stops().findByIds(Set.of()));
	}

	@Test
	void stopsOfActiveTripsAreSearchedByCodeOrPartOfTheNameIgnoringCase() {
		Fixture f = fixture(); // НДК, code 0001
		Stop studentski = repos.stops().upsert(new Stop(null, "S2", "0002", "Студентски град", 42.65, 23.34));
		Stop ndkCode = repos.stops().upsert(new Stop(null, "S3", "ндк", "Бул. България", 42.68, 23.31));
		Stop ndk2 = repos.stops().upsert(new Stop(null, "S4", null, "Метростанция НДК", 42.68, 23.32));
		Stop withoutTrips = repos.stops().upsert(new Stop(null, "S5", "0005", "НДК 2", 42.68, 23.32));
		Stop onlyInactive = repos.stops().upsert(new Stop(null, "S6", "0006", "Зад НДК", 42.68, 23.32));
		Trip old = trip("OLD", f.route(), DayType.WEEKDAY, true);
		repos.stopTimes().upsertAll(List.of(
				new StopTime(f.trip().id(), 1, studentski.id(), ServiceTime.parse("25:20:00")),
				new StopTime(f.trip().id(), 2, ndkCode.id(), ServiceTime.parse("25:30:00")),
				new StopTime(f.trip().id(), 3, ndk2.id(), ServiceTime.parse("25:40:00")),
				new StopTime(old.id(), 1, onlyInactive.id(), ServiceTime.parse("08:00:00"))));
		repos.trips().deactivateAllExcept(Set.of(f.trip().gtfsTripId()));

		// The code matches first; then by name: "Метростанция НДК" before "НДК".
		assertEquals(List.of(ndkCode, ndk2, f.stop()), repos.stops().searchActive("Ндк", 20));
		assertEquals(List.of(ndkCode, ndk2), repos.stops().searchActive("ндк", 2));
		assertEquals(List.of(studentski), repos.stops().searchActive("0002", 20));
		assertEquals(List.of(studentski), repos.stops().searchActive("ски гр", 20));
		assertEquals(List.of(), repos.stops().searchActive("000", 20));
		assertEquals(List.of(), repos.stops().searchActive("%", 20));
		assertFalse(repos.stops().searchActive("НДК", 20).contains(withoutTrips));
	}

	@Test
	void deactivatesTripsMissingFromNewTimetable() {
		Route route = repos.routes().upsert(new Route(null, "TM5", "5", VehicleType.TRAM));
		for (String id : List.of("A", "B", "C")) {
			repos.trips().upsert(new Trip(null, id, route.id(), DayType.WEEKDAY, null, true));
		}

		assertEquals(1, repos.trips().deactivateAllExcept(Set.of("A", "C")));
		assertFalse(repos.trips().findByGtfsTripId("B").orElseThrow().active());
		assertTrue(repos.trips().findByGtfsTripId("A").orElseThrow().active());
		// Trips that are already inactive are not counted again.
		assertEquals(0, repos.trips().deactivateAllExcept(Set.of("A", "C")));

		// The trip returns to the timetable: upsert reactivates it with the same key.
		Trip before = repos.trips().findByGtfsTripId("B").orElseThrow();
		Trip after = repos.trips().upsert(new Trip(null, "B", route.id(), DayType.WEEKDAY, null, true));
		assertEquals(before.id(), after.id());
		assertTrue(repos.trips().findByGtfsTripId("B").orElseThrow().active());

		assertEquals(3, repos.trips().deactivateAllExcept(Set.of()));
		assertTrue(repos.trips().findByGtfsTripId("missing").isEmpty());
	}

	@Test
	void tripsAreFoundByIdsIncludingInactiveOnes() {
		Fixture f = fixture();
		Trip weekend = trip("SAT", f.route(), DayType.WEEKEND, true);
		Trip old = trip("OLD", f.route(), DayType.WEEKDAY, true);
		trip("OTHER", f.route(), DayType.WEEKDAY, true);
		repos.trips().deactivateAllExcept(Set.of("T1", "SAT", "OTHER"));

		List<Trip> found = repos.trips().findByIds(Set.of(old.id(), f.trip().id(), weekend.id(), old.id() + 1000));

		assertEquals(List.of("T1", "SAT", "OLD"), found.stream().map(Trip::gtfsTripId).toList());
		assertEquals(DayType.WEEKEND, found.get(1).dayType());
		assertFalse(found.get(2).active());
		assertEquals(List.of(), repos.trips().findByIds(Set.of()));
	}

	@Test
	void activeTripsOfALineAreFoundByDayTypeInIdOrder() {
		Fixture f = fixture(); // T1, tram 5, weekday
		Trip second = trip("T2", f.route(), DayType.WEEKDAY, true);
		trip("SAT", f.route(), DayType.WEEKEND, true);
		trip("OLD", f.route(), DayType.WEEKDAY, true);
		Route trolleybus5 = repos.routes().upsert(new Route(null, "TB5", "5", VehicleType.TROLLEYBUS));
		trip("TB", trolleybus5, DayType.WEEKDAY, true);
		repos.trips().deactivateAllExcept(Set.of("T1", "T2", "SAT", "TB"));

		assertEquals(List.of(f.trip(), second), repos.trips().findActiveByLine(TRAM_5, DayType.WEEKDAY));
		assertEquals(List.of("SAT"), repos.trips().findActiveByLine(TRAM_5, DayType.WEEKEND).stream()
				.map(Trip::gtfsTripId).toList());
		assertEquals(List.of(), repos.trips().findActiveByLine(new LineKey("6", VehicleType.TRAM), DayType.WEEKDAY));
	}

	@Test
	void stopTimesAreUpsertedAndFoundByTripAndSequence() {
		Fixture f = fixture();

		repos.stopTimes().upsertAll(List.of(new StopTime(f.trip().id(), 0, f.stop().id(),
				ServiceTime.parse("25:20:00"))));

		assertEquals(ServiceTime.parse("25:20:00"),
				repos.stopTimes().find(f.trip().id(), 0).orElseThrow().scheduledArrival());
		assertTrue(repos.stopTimes().find(f.trip().id(), 99).isEmpty());
	}

	@Test
	void stopTimesAreFoundByTripsInOrder() {
		Fixture f = fixture();
		Trip second = trip("T2", f.route(), DayType.WEEKDAY, true);
		Trip other = trip("T3", f.route(), DayType.WEEKDAY, true);
		StopTime later = new StopTime(second.id(), 2, f.stop().id(), ServiceTime.parse("08:10:00"));
		StopTime earlier = new StopTime(second.id(), 1, f.stop().id(), ServiceTime.parse("08:00:00"));
		repos.stopTimes().upsertAll(List.of(later, earlier,
				new StopTime(other.id(), 1, f.stop().id(), ServiceTime.parse("09:00:00"))));

		List<StopTime> found = repos.stopTimes().findByTrips(Set.of(f.trip().id(), second.id()));

		assertEquals(List.of(new StopTime(f.trip().id(), 0, f.stop().id(), ServiceTime.parse("25:10:00")), earlier,
				later), found);
		assertEquals(List.of(), repos.stopTimes().findByTrips(Set.of()));
	}

	@Test
	void stopTimeOfUnknownTripIsRejected() {
		Fixture f = fixture();

		assertThrows(DataIntegrityViolationException.class, () -> repos.stopTimes()
				.upsertAll(List.of(new StopTime(f.trip().id() + 1000, 0, f.stop().id(), ServiceTime.parse("08:00:00")))));
	}

	@Test
	void scheduleAtStopHasOnlyActiveTripsOfTheDayTypeOrderedByTime() {
		Fixture f = fixture(); // 25:10, weekday
		Trip early = trip("EARLY", f.route(), DayType.WEEKDAY, true);
		Trip inactive = trip("OLD", f.route(), DayType.WEEKDAY, true);
		Trip weekend = trip("SAT", f.route(), DayType.WEEKEND, true);
		repos.stopTimes().upsertAll(List.of(
				new StopTime(early.id(), 3, f.stop().id(), ServiceTime.parse("07:45:00")),
				new StopTime(inactive.id(), 3, f.stop().id(), ServiceTime.parse("09:00:00")),
				new StopTime(weekend.id(), 3, f.stop().id(), ServiceTime.parse("10:00:00"))));
		repos.trips().deactivateAllExcept(Set.of(f.trip().gtfsTripId(), "EARLY", "SAT"));

		List<ScheduledVisit> weekday = repos.stopTimes().findActiveByStop(f.stop().id(), DayType.WEEKDAY);

		assertEquals(List.of("EARLY", "T1"), weekday.stream().map(v -> v.trip().gtfsTripId()).toList());
		ScheduledVisit first = weekday.get(0);
		assertEquals(f.route(), first.route());
		assertEquals(ServiceTime.parse("07:45:00"), first.stopTime().scheduledArrival());
		assertEquals("Княжево", weekday.get(1).trip().headsign());
		assertEquals(List.of("SAT"), repos.stopTimes().findActiveByStop(f.stop().id(), DayType.WEEKEND).stream()
				.map(v -> v.trip().gtfsTripId()).toList());
	}

	/** Tram 5, one stop, and one weekday trip that is at the stop at 25:10:00. */
	public record Fixture(Route route, Stop stop, Trip trip) {
	}

	protected Fixture fixture() {
		Route route = repos.routes().upsert(new Route(null, "TM5", "5", VehicleType.TRAM));
		Stop stop = repos.stops().upsert(new Stop(null, "S1", "0001", "НДК", 42.684512, 23.318611));
		Trip trip = repos.trips().upsert(new Trip(null, "T1", route.id(), DayType.WEEKDAY, "Княжево", true));
		repos.stopTimes().upsertAll(List.of(new StopTime(trip.id(), 0, stop.id(), ServiceTime.parse("25:10:00"))));
		return new Fixture(route, stop, trip);
	}

	private Trip trip(String gtfsTripId, Route route, DayType dayType, boolean active) {
		return repos.trips().upsert(new Trip(null, gtfsTripId, route.id(), dayType, null, active));
	}

	protected static ArrivalObservation observation(Trip trip, int stopSequence, Instant actual) {
		return new ArrivalObservation(null, trip.id(), stopSequence, SERVICE_DATE, ServiceTime.parse("25:10:00"),
				actual);
	}

	protected static Instant sofia(int dayOfMonth, int hour, int minute) {
		return ZonedDateTime.of(2026, 12, dayOfMonth, hour, minute, 0, 0, ServiceTime.SOFIA).toInstant();
	}
}
