package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.GtfsZip;
import com.latemeter.data.feed.InvalidScheduleException;
import com.latemeter.data.repository.inmemory.InMemoryDatabase;
import com.latemeter.data.repository.inmemory.InMemoryRouteRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopTimeRepository;
import com.latemeter.data.repository.inmemory.InMemoryTripRepository;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Stop;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;

class ScheduleImportServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
	private static final LineKey BUS_604 = new LineKey("604", VehicleType.BUS);
	private static final LineKey TROLLEYBUS_6 = new LineKey("6", VehicleType.TROLLEYBUS);
	private static final LineKey TRAM_20 = new LineKey("20", VehicleType.TRAM);
	private static final List<LineKey> TRACKED = List.of(BUS_604, TROLLEYBUS_6, TRAM_20);

	@TempDir
	private Path folder;

	private final InMemoryDatabase db = new InMemoryDatabase();
	private final InMemoryStopRepository stops = new InMemoryStopRepository(db);
	private final InMemoryTripRepository trips = new InMemoryTripRepository(db);
	private final InMemoryStopTimeRepository stopTimes = new InMemoryStopTimeRepository(db);
	private final ServiceCalendar calendar = new ServiceCalendar();

	@Test
	void importsOnlyTrackedLinesAndTheirStops() {
		ImportReport report = importOn(TODAY, GtfsZip.small());

		assertEquals(new ImportReport(2, 3, 2, 6, 0, List.of(TRAM_20), List.of(), List.of()), report);
		assertTrue(trip("604-WEEKDAY").active());
		assertTrue(trips.findByGtfsTripId("1-WEEKDAY").isEmpty());
		assertEquals(List.of(), stopsWithCode("0003"));
	}

	@Test
	void trackedLineWithoutTripsIsSkippedAndReportedAsMissing() {
		GtfsZip withoutTrolleybusTrips = GtfsZip.small().replace("trips.txt", "6-NIGHT,TB6", "6-NIGHT,A1");

		ImportReport report = importOn(TODAY, withoutTrolleybusTrips);

		assertEquals(1, report.lines());
		assertTrue(report.missingLines().contains(TROLLEYBUS_6));
	}

	@Test
	void dayTypeFollowsTheMajorityOfTheServiceDates() {
		importOn(TODAY, GtfsZip.small());

		assertEquals(DayType.WEEKDAY, trip("604-WEEKDAY").dayType());
		// The weekend service also runs on Friday, 25 Dec.
		assertEquals(DayType.WEEKEND, trip("604-WEEKEND").dayType());
	}

	@Test
	void oneDayAndDistantServicesAreNotImported() {
		importOn(TODAY, GtfsZip.small());

		assertTrue(trips.findByGtfsTripId("604-ONE-DAY").isEmpty());
		assertTrue(trips.findByGtfsTripId("604-SPRING").isEmpty());
	}

	@Test
	void serviceMustRunFromTodayTo29DaysAhead() {
		LocalDate springStart = LocalDate.of(2027, 3, 24);
		GtfsZip zip = GtfsZip.small()
				.replace("calendar_dates.txt", "WD,20261223,1", "WD,20270301,1")
				.replace("calendar_dates.txt", "SPRING,20270325,1",
						"SPRING,20270325,1\nSPRING,20270326,1\nSPRING,20270329,1\nSPRING,20270330,1");

		importOn(springStart.minusDays(30), zip);
		assertTrue(trips.findByGtfsTripId("604-SPRING").isEmpty());

		importOn(springStart.minusDays(29), zip);
		assertTrue(trip("604-SPRING").active());

		importOn(springStart.plusDays(1), zip);
		assertTrue(trip("604-SPRING").active());
	}

	@Test
	void specialServiceWithFewerThanFiveDatesIsNotImported() {
		// Like 280 on 29-31 Dec 2026: a weekday timetable of its own, between the holidays.
		String between = "ONE,20261229,1\nONE,20261230,1\nONE,20261231,1";
		GtfsZip special = GtfsZip.small().replace("calendar_dates.txt", "ONE,20261218,1", between);
		LocalDate wednesday = LocalDate.of(2026, 12, 23);

		importOn(wednesday, special);
		assertTrue(trips.findByGtfsTripId("604-ONE-DAY").isEmpty(), "3 dates");

		importOn(wednesday, GtfsZip.small().replace("calendar_dates.txt", "ONE,20261218,1",
				between + "\nONE,20270104,1\nONE,20270105,1"));
		assertTrue(trip("604-ONE-DAY").active(), "5 dates");
	}

	@Test
	void weekdayTripsStayActiveOverTheHolidays() {
		// The weekday service runs until Wednesday 23 Dec and again from Monday 4 Jan.
		GtfsZip zip = GtfsZip.small().replace("calendar_dates.txt", "WD,20261223,1", "WD,20261223,1\nWD,20270104,1");

		importOn(LocalDate.of(2026, 12, 23), zip);
		ImportReport report = importOn(LocalDate.of(2026, 12, 24), zip);

		assertEquals(0, report.deactivatedTrips());
		assertTrue(trip("604-WEEKDAY").active());
		assertTrue(trip("604-WEEKEND").active());
	}

	@Test
	void tripThatReturnsToTheTimetableIsActiveAgain() {
		importOn(TODAY, GtfsZip.small());
		int tripId = trip("604-WEEKEND").id();
		importOn(TODAY, GtfsZip.small().replace("trips.txt", "604-WEEKEND,A91", "604-WEEKEND,A1"));
		assertFalse(trip("604-WEEKEND").active());

		ImportReport report = importOn(TODAY, GtfsZip.small());

		assertEquals(0, report.deactivatedTrips());
		assertTrue(trip("604-WEEKEND").active());
		assertEquals(tripId, trip("604-WEEKEND").id());
	}

	@Test
	void demoImportsTheServicesOfTheRecordedDaysEvenIfTheyHaveEnded() {
		// Recorded Monday 21 to Sunday 27 Dec: the weekday service runs only until Wednesday 23.
		DateRange recorded = new DateRange(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 27));

		importOn(LocalDate.of(2026, 12, 27), GtfsZip.small());
		assertTrue(trips.findByGtfsTripId("604-WEEKDAY").isEmpty(), "today + 29 days leaves it out");

		ImportReport report = importWith(ScheduleSelector.forDays(TRACKED, recorded), GtfsZip.small());

		assertEquals(0, report.deactivatedTrips());
		assertTrue(trip("604-WEEKDAY").active());
		assertTrue(trip("604-WEEKEND").active());
		assertTrue(trip("6-NIGHT").active());
		// The other rules stay: no one-day service, nothing outside the days.
		assertTrue(trips.findByGtfsTripId("604-ONE-DAY").isEmpty());
		assertTrue(trips.findByGtfsTripId("604-SPRING").isEmpty());
	}

	@Test
	void dayTypeOfADateComesFromTheServicesThatRunOnIt() {
		importOn(TODAY, GtfsZip.small());

		// Friday 25 December runs the weekend service, as Christmas does in the real timetable.
		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(LocalDate.of(2026, 12, 25)));
		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(LocalDate.of(2026, 12, 23)));
		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(LocalDate.of(2026, 12, 19)));
		// Thursday 24 December: no imported service runs, so the day of the week decides.
		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(LocalDate.of(2026, 12, 24)));
	}

	@Test
	void specialServiceThatIsNotImportedDoesNotChangeTheDayType() {
		// Three dates, two of them a weekend: a weekend service, but too short to be imported.
		importOn(TODAY, GtfsZip.small().replace("calendar_dates.txt", "ONE,20261218,1",
				"ONE,20261228,1\nONE,20270102,1\nONE,20270103,1"));

		assertTrue(trips.findByGtfsTripId("604-ONE-DAY").isEmpty());
		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(LocalDate.of(2026, 12, 28)));
	}

	@Test
	void failedImportKeepsTheDayTypesOfTheLastGoodOne() {
		importOn(TODAY, GtfsZip.small());

		assertThrows(InvalidScheduleException.class,
				() -> importOn(TODAY, GtfsZip.small().withFile("calendar.txt", "service_id,monday\n")));

		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(LocalDate.of(2026, 12, 25)));
	}

	@Test
	void demoWindowIncludesBothEnds() {
		LocalDate lastWeekday = LocalDate.of(2026, 12, 23);

		importWith(ScheduleSelector.forDays(TRACKED, new DateRange(lastWeekday, lastWeekday)), GtfsZip.small());
		assertTrue(trip("604-WEEKDAY").active());
		assertTrue(trips.findByGtfsTripId("604-WEEKEND").isEmpty());

		DateRange holidays = new DateRange(lastWeekday.plusDays(1), LocalDate.of(2026, 12, 25));
		importWith(ScheduleSelector.forDays(TRACKED, holidays), GtfsZip.small());
		assertFalse(trip("604-WEEKDAY").active());
		assertTrue(trip("604-WEEKEND").active());
	}

	@Test
	void repeatedImportUpdatesInsteadOfDuplicating() {
		importOn(TODAY, GtfsZip.small());
		int tripId = trip("604-WEEKDAY").id();
		Stop stop = stopsWithCode("0001").get(0);

		ImportReport report = importOn(TODAY, GtfsZip.small()
				.replace("trips.txt", "604-WEEKDAY,A91,WD,ГАРА ИСКЪР", "604-WEEKDAY,A91,WD,ДРУЖБА")
				.replace("stops.txt", "НДК", "НДК 2"));

		assertEquals(new ImportReport(2, 3, 2, 6, 0, List.of(TRAM_20), List.of(), List.of()), report);
		assertEquals(tripId, trip("604-WEEKDAY").id());
		assertEquals("ДРУЖБА", trip("604-WEEKDAY").headsign());
		assertEquals(List.of(stop.id()), stopsWithCode("0001").stream().map(Stop::id).toList());
		assertEquals("НДК 2", stopsWithCode("0001").get(0).name());
		assertEquals(2, stopTimes.findActiveByStop(stop.id(), DayType.WEEKDAY).size());
	}

	@Test
	void tripMissingFromTheNewTimetableBecomesInactive() {
		importOn(TODAY, GtfsZip.small());

		ImportReport report = importOn(TODAY, GtfsZip.small().replace("trips.txt", "604-WEEKEND,A91", "604-WEEKEND,A1"));

		assertEquals(1, report.deactivatedTrips());
		assertFalse(trip("604-WEEKEND").active());
		assertTrue(trip("604-WEEKDAY").active());
	}

	@Test
	void changedTimeOfKnownTripIsReported() {
		importOn(TODAY, GtfsZip.small());

		ImportReport report = importOn(TODAY, GtfsZip.small()
				.replace("stop_times.txt", "604-WEEKDAY,08:10:00", "604-WEEKDAY,08:12:00"));

		assertEquals(List.of("604-WEEKDAY"), report.tripsWithChangedTimes());
		assertEquals(List.of(), report.tripsWithMissingStops());
		assertEquals(ServiceTime.parse("08:12:00"), arrival("604-WEEKDAY", 2));
	}

	@Test
	void knownTripWithoutOneOfItsStopsIsReported() {
		importOn(TODAY, GtfsZip.small());

		ImportReport report = importOn(TODAY, GtfsZip.small()
				.replace("stop_times.txt", "604-WEEKDAY,08:10:00,08:10:00,S2,2\n", ""));

		assertEquals(List.of("604-WEEKDAY"), report.tripsWithMissingStops());
		assertEquals(List.of(), report.tripsWithChangedTimes());
	}

	@Test
	void timeAfterMidnightIsKeptAsWritten() {
		importOn(TODAY, GtfsZip.small());

		assertEquals(ServiceTime.parse("25:10:00"), arrival("6-NIGHT", 2));
	}

	@Test
	void quotedNamesAreReadCorrectly() {
		importOn(TODAY, GtfsZip.small());

		assertEquals("Бул. \"Хр. Ботев\", център", trip("6-NIGHT").headsign());
		assertEquals("Автостанция \"Юг\", сектор 1", stopsWithCode("0002").get(0).name());
	}

	@Test
	void unreadableFileChangesNothing() throws IOException {
		importOn(TODAY, GtfsZip.small());
		byte[] good = Files.readAllBytes(GtfsZip.small().writeTo(folder.resolve("good.zip")));

		assertRejected(folder.resolve("missing.zip"));
		assertRejected(Files.createFile(folder.resolve("empty.zip")));
		assertRejected(Files.writeString(folder.resolve("page.zip"), "<html>Service unavailable</html>"));
		assertRejected(Files.write(folder.resolve("cut.zip"), Arrays.copyOf(good, good.length / 2)));
	}

	@Test
	void timetableWithUnusableContentChangesNothing() {
		importOn(TODAY, GtfsZip.small());

		assertRejected(GtfsZip.small().withoutFile("stop_times.txt"));
		assertRejected(GtfsZip.small().withFile("trips.txt", ""));
		assertRejected(GtfsZip.small().withFile("stop_times.txt", "trip_id,arrival_time,stop_id,stop_sequence\n"));
		assertRejected(GtfsZip.small().replace("stop_times.txt", "604-WEEKDAY,08:10:00", "604-WEEKDAY,"));
		assertRejected(GtfsZip.small().replace("stops.txt", "S2,0002", "S9,0002"));
		assertRejected(GtfsZip.small().withFile("calendar.txt", "service_id,monday\n"));
	}

	@Test
	void timetableWithoutAnyTrackedLineChangesNothing() {
		importOn(TODAY, GtfsZip.small());

		assertRejected(GtfsZip.small().replace("routes.txt", ",604,", ",605,").replace("routes.txt", ",6,", ",9,"));
	}

	private void assertRejected(GtfsZip zip) {
		assertRejected(zip.writeTo(folder.resolve("rejected.zip")));
	}

	private void assertRejected(Path zip) {
		assertThrows(InvalidScheduleException.class, () -> importOn(TODAY, zip));
		for (String id : List.of("604-WEEKDAY", "604-WEEKEND", "6-NIGHT")) {
			assertTrue(trip(id).active(), id);
		}
		assertEquals(ServiceTime.parse("08:10:00"), arrival("604-WEEKDAY", 2));
	}

	private ImportReport importOn(LocalDate today, GtfsZip zip) {
		return importOn(today, zip.writeTo(folder.resolve("gtfs.zip")));
	}

	private ImportReport importOn(LocalDate today, Path zip) {
		Clock clock = Clock.fixed(ServiceTime.parse("04:30:00").toInstant(today), ServiceTime.SOFIA);
		return importWith(new ScheduleSelector(TRACKED, clock), zip);
	}

	private ImportReport importWith(ScheduleSelector selector, GtfsZip zip) {
		return importWith(selector, zip.writeTo(folder.resolve("gtfs.zip")));
	}

	private ImportReport importWith(ScheduleSelector selector, Path zip) {
		return new ScheduleImportService(GtfsZip.sourceOf(zip), selector, new InMemoryRouteRepository(db), stops,
				trips, stopTimes, TransactionOperations.withoutTransaction(), calendar).importSchedule();
	}

	/** Through the stop search of the page: the import keeps only stops of active trips. */
	private List<Stop> stopsWithCode(String code) {
		return stops.searchActive(code, 20).stream().filter(stop -> code.equals(stop.code())).toList();
	}

	private Trip trip(String gtfsTripId) {
		return trips.findByGtfsTripId(gtfsTripId).orElseThrow();
	}

	private ServiceTime arrival(String gtfsTripId, int stopSequence) {
		return stopTimes.findByTrips(Set.of(trip(gtfsTripId).id())).stream()
				.filter(time -> time.stopSequence() == stopSequence).findFirst().orElseThrow().scheduledArrival();
	}
}
