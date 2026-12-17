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
 * Какво обещават хранилищата, независимо от реализацията. Едни и същи тестове
 * минават срещу версиите в паметта (InMemoryRepositoriesTest, при ./mvnw test)
 * и срещу PostgreSQL (JdbcRepositoriesIT, при ./mvnw verify -Pit). Така версиите
 * в паметта се държат доказано като истинските.
 */
public abstract class RepositoryContract {

	// public: подкласовете в други пакети трябва да могат да викат конструктора.
	public record Repositories(RouteRepository routes, StopRepository stops, TripRepository trips,
			StopTimeRepository stopTimes, ArrivalObservationRepository observations) {
	}

	/** Нов комплект хранилища върху празни данни. */
	protected abstract Repositories createRepositories();

	protected static final LocalDate SERVICE_DATE = LocalDate.of(2026, 12, 15); // вторник
	protected static final LineKey TRAM_5 = new LineKey("5", VehicleType.TRAM);

	protected Repositories repos;

	@BeforeEach
	void createEmptyRepositories() {
		repos = createRepositories();
	}

	// --- Линия, курс, час на спирка и наблюдение: запис и четене ---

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
		// Закъснението идва само от delay(): 25:10 на 15.12 е 01:10 на 16.12.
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
		// Подаден е грешен час по разписание; той не се записва.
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

	// --- Търсене на наблюдения ---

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

	// --- Импорт: upsert и деактивиране ---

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
	void deactivatesTripsMissingFromNewTimetable() {
		Route route = repos.routes().upsert(new Route(null, "TM5", "5", VehicleType.TRAM));
		for (String id : List.of("A", "B", "C")) {
			repos.trips().upsert(new Trip(null, id, route.id(), DayType.WEEKDAY, null, true));
		}

		assertEquals(1, repos.trips().deactivateAllExcept(Set.of("A", "C")));
		assertFalse(repos.trips().findByGtfsTripId("B").orElseThrow().active());
		assertTrue(repos.trips().findByGtfsTripId("A").orElseThrow().active());
		// Вече неактивните не се броят повторно.
		assertEquals(0, repos.trips().deactivateAllExcept(Set.of("A", "C")));

		// Курсът се връща в разписанието: upsert го прави отново активен, със същия ключ.
		Trip before = repos.trips().findByGtfsTripId("B").orElseThrow();
		Trip after = repos.trips().upsert(new Trip(null, "B", route.id(), DayType.WEEKDAY, null, true));
		assertEquals(before.id(), after.id());
		assertTrue(repos.trips().findByGtfsTripId("B").orElseThrow().active());

		assertEquals(3, repos.trips().deactivateAllExcept(Set.of()));
		assertTrue(repos.trips().findByGtfsTripId("missing").isEmpty());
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
	void stopTimeOfUnknownTripIsRejected() {
		Fixture f = fixture();

		assertThrows(DataIntegrityViolationException.class, () -> repos.stopTimes()
				.upsertAll(List.of(new StopTime(f.trip().id() + 1000, 0, f.stop().id(), ServiceTime.parse("08:00:00")))));
	}

	// --- Разписание на спирка ---

	@Test
	void scheduleAtStopHasOnlyActiveTripsOfTheDayTypeOrderedByTime() {
		Fixture f = fixture(); // 25:10, делник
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

	// --- Помощни ---

	/** Трамвай 5, една спирка, един делничен курс, който е на спирката в 25:10:00. */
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
