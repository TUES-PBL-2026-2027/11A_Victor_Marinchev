package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.latemeter.data.feed.FeedStopTime;
import com.latemeter.data.feed.FeedTrip;
import com.latemeter.data.feed.InvalidScheduleException;
import com.latemeter.data.feed.Schedule;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Stop;
import com.latemeter.model.VehicleType;

/** The rules of what is imported, on a timetable built in memory instead of a ZIP. */
class ScheduleSelectorTest {

	/** Thursday. */
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
	private static final LineKey TRAM_5 = new LineKey("5", VehicleType.TRAM);
	private static final LineKey BUS_604 = new LineKey("604", VehicleType.BUS);

	/** Thursday 17 to Wednesday 23 December without the weekend: five weekdays. */
	private static final List<LocalDate> WEEKDAYS = List.of(day(17), day(18), day(21), day(22), day(23));
	/** Four weekend days and Friday 25 December, a holiday with the weekend timetable. */
	private static final List<LocalDate> WEEKENDS = List.of(day(19), day(20), day(25), day(26), day(27));

	private final TestSchedule schedule = new TestSchedule();

	@Test
	void onlyTrackedLinesAreSelectedAndAMissingOneIsReported() {
		schedule.route("TM5", TRAM_5).trip("T1", "TM5", "WD", WEEKDAYS);
		schedule.route("TM1", new LineKey("1", VehicleType.TRAM)).trip("OTHER", "TM1", "WD", WEEKDAYS);

		SelectedSchedule selected = selectorOn(TODAY, TRAM_5, BUS_604).select(schedule);

		assertEquals(List.of("TM5"), selected.routes().stream().map(Route::gtfsRouteId).toList());
		assertEquals(List.of("T1"), tripIds(selected));
		assertEquals(List.of(BUS_604), selected.missingLines());
	}

	@Test
	void aServiceNeedsAtLeastFiveDates() {
		schedule.route("TM5", TRAM_5)
				.trip("FIVE", "TM5", "WD", WEEKDAYS)
				.trip("FOUR", "TM5", "SPECIAL", WEEKDAYS.subList(0, 4));

		assertEquals(List.of("FIVE"), tripIds(selectorOn(TODAY, TRAM_5).select(schedule)));
	}

	@Test
	void aServiceMustRunFromTodayTo29DaysAhead() {
		LocalDate in29Days = TODAY.plusDays(29);
		List<LocalDate> fromDay29 = Stream.iterate(in29Days, date -> date.plusDays(1)).limit(5).toList();
		schedule.route("TM5", TRAM_5).trip("LATER", "TM5", "LATER", fromDay29);

		assertEquals(List.of("LATER"), tripIds(selectorOn(TODAY, TRAM_5).select(schedule)));
		assertThrows(InvalidScheduleException.class, () -> selectorOn(TODAY.minusDays(1), TRAM_5).select(schedule));
		assertThrows(InvalidScheduleException.class,
				() -> selectorOn(fromDay29.getLast().plusDays(1), TRAM_5).select(schedule));
	}

	@Test
	void theDayTypeOfAServiceIsTheTypeOfMostOfItsDates() {
		schedule.route("TM5", TRAM_5)
				.trip("T1", "TM5", "WD", WEEKDAYS)
				.trip("T2", "TM5", "WE", WEEKENDS);

		SelectedSchedule selected = selectorOn(TODAY, TRAM_5).select(schedule);

		assertEquals(Map.of("WD", DayType.WEEKDAY, "WE", DayType.WEEKEND), selected.dayTypes());
		// The holiday on a Friday has the weekend timetable, as the vehicles run it.
		assertEquals(Set.of(DayType.WEEKEND), selected.dayTypesByDate().get(day(25)));
		assertEquals(Set.of(DayType.WEEKDAY), selected.dayTypesByDate().get(day(17)));
	}

	@Test
	void aTripWithoutStopTimesIsLeftOut() {
		schedule.route("TM5", TRAM_5)
				.trip("T1", "TM5", "WD", WEEKDAYS)
				.tripWithoutStops("EMPTY", "TM5", "WD");

		assertEquals(List.of("T1"), tripIds(selectorOn(TODAY, TRAM_5).select(schedule)));
	}

	@Test
	void noTripOfAnyTrackedLineStopsTheImport() {
		schedule.route("TM5", TRAM_5);

		assertThrows(InvalidScheduleException.class, () -> selectorOn(TODAY, TRAM_5).select(schedule));
	}

	@Test
	void aStopMissingFromTheStopsStopsTheImport() {
		schedule.route("TM5", TRAM_5).trip("T1", "TM5", "WD", WEEKDAYS);
		schedule.stops.removeIf(stop -> stop.gtfsStopId().equals("B"));

		InvalidScheduleException e = assertThrows(InvalidScheduleException.class,
				() -> selectorOn(TODAY, TRAM_5).select(schedule));
		assertTrue(e.getMessage().contains("stops.txt"), e.getMessage());
	}

	@Test
	void theDemoSelectsTheServicesOfTheRecordedDays() {
		schedule.route("TM5", TRAM_5).trip("T1", "TM5", "WD", WEEKDAYS);
		DateRange recorded = new DateRange(day(21), day(23));

		// A month later the normal window has none of these dates; the days of the recording do.
		assertThrows(InvalidScheduleException.class,
				() -> selectorOn(TODAY.plusMonths(1), TRAM_5).select(schedule));
		assertEquals(List.of("T1"), tripIds(ScheduleSelector.forDays(List.of(TRAM_5), recorded).select(schedule)));
	}

	private static ScheduleSelector selectorOn(LocalDate today, LineKey... tracked) {
		Clock clock = Clock.fixed(ServiceTime.parse("12:00:00").toInstant(today), ServiceTime.SOFIA);
		return new ScheduleSelector(List.of(tracked), clock);
	}

	private static List<String> tripIds(SelectedSchedule selected) {
		return selected.trips().stream().map(FeedTrip::gtfsTripId).sorted().toList();
	}

	private static LocalDate day(int december) {
		return LocalDate.of(2026, 12, december);
	}

	/** A timetable in memory: every trip stops at A and then B. */
	private static final class TestSchedule implements Schedule {

		private final List<Route> routes = new ArrayList<>();
		private final List<FeedTrip> trips = new ArrayList<>();
		private final Map<String, Set<LocalDate>> serviceDates = new HashMap<>();
		private final List<FeedStopTime> stopTimes = new ArrayList<>();
		private final List<Stop> stops = new ArrayList<>(List.of(stop("A"), stop("B")));

		TestSchedule route(String gtfsRouteId, LineKey line) {
			routes.add(new Route(null, gtfsRouteId, line.number(), line.type()));
			return this;
		}

		TestSchedule trip(String gtfsTripId, String gtfsRouteId, String serviceId, List<LocalDate> dates) {
			tripWithoutStops(gtfsTripId, gtfsRouteId, serviceId);
			serviceDates.computeIfAbsent(serviceId, id -> new HashSet<>()).addAll(dates);
			stopTimes.add(new FeedStopTime(gtfsTripId, 1, "A", ServiceTime.parse("08:00:00")));
			stopTimes.add(new FeedStopTime(gtfsTripId, 2, "B", ServiceTime.parse("08:05:00")));
			return this;
		}

		TestSchedule tripWithoutStops(String gtfsTripId, String gtfsRouteId, String serviceId) {
			trips.add(new FeedTrip(gtfsTripId, gtfsRouteId, serviceId, null));
			return this;
		}

		@Override
		public List<Route> routes() {
			return List.copyOf(routes);
		}

		@Override
		public List<FeedTrip> trips(Set<String> gtfsRouteIds) {
			return trips.stream().filter(trip -> gtfsRouteIds.contains(trip.gtfsRouteId())).toList();
		}

		@Override
		public Map<String, Set<LocalDate>> serviceDates(Set<String> serviceIds) {
			return serviceDates.entrySet().stream()
					.filter(entry -> serviceIds.contains(entry.getKey()))
					.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
		}

		@Override
		public List<FeedStopTime> stopTimes(Set<String> gtfsTripIds) {
			return stopTimes.stream().filter(time -> gtfsTripIds.contains(time.gtfsTripId())).toList();
		}

		@Override
		public List<Stop> stops(Set<String> gtfsStopIds) {
			return stops.stream().filter(stop -> gtfsStopIds.contains(stop.gtfsStopId())).toList();
		}

		@Override
		public void close() {
			// Nothing to release in memory.
		}

		private static Stop stop(String gtfsStopId) {
			return new Stop(null, gtfsStopId, gtfsStopId, gtfsStopId, 42.7, 23.3);
		}
	}
}
