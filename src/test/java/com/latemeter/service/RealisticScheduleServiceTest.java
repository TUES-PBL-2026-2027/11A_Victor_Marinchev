package com.latemeter.service;

import static com.latemeter.service.AnalysisFixture.FRI;
import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.SAT;
import static com.latemeter.service.AnalysisFixture.SUN;
import static com.latemeter.service.AnalysisFixture.TRAM_5;
import static com.latemeter.service.AnalysisFixture.TROLLEYBUS_5;
import static com.latemeter.service.AnalysisFixture.TUE;
import static com.latemeter.service.AnalysisFixture.WED;
import static com.latemeter.service.AnalysisFixture.few;
import static com.latemeter.service.AnalysisFixture.min;
import static com.latemeter.service.AnalysisFixture.notEnough;
import static com.latemeter.service.AnalysisFixture.ok;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Stop;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.DelayEstimator;
import com.latemeter.service.estimation.MedianDelayEstimator;
import com.latemeter.service.estimation.PercentileDelayEstimator;

class RealisticScheduleServiceTest {

	private static final DateRange WEEK = new DateRange(MON, SUN);
	private static final DelayEstimator MEDIAN = new MedianDelayEstimator();
	private static final DelayEstimator PERCENTILE_90 = new PercentileDelayEstimator(90);

	private final AnalysisFixture f = new AnalysisFixture();
	private final RealisticScheduleService service = new RealisticScheduleService(f.stopTimes, f.observations,
			f.trips, f.routes);

	private Trip tram0805;
	private Trip tram0905;

	/**
	 * Weekday, tram 5: 08:05 on 2 days (+1, +4), 08:25 on 2 days (+2, +10), 08:45 on 1 day (+3),
	 * 09:05 on 2 days (+2, +6). Trolleybus 5 at 08:15 on 3 days (0, +1, +2). Weekend, tram 5:
	 * 08:30 on 2 days (−1, +0:30), 08:50 on 1 day (+5).
	 */
	@BeforeEach
	void morningAtTheStop() {
		tram0805 = f.trip(TRAM_5, DayType.WEEKDAY, "08:05:00");
		Trip trolleybus0815 = f.trip(TROLLEYBUS_5, DayType.WEEKDAY, "08:15:00");
		Trip tram0825 = f.trip(TRAM_5, DayType.WEEKDAY, "08:25:00");
		Trip tram0845 = f.trip(TRAM_5, DayType.WEEKDAY, "08:45:00");
		tram0905 = f.trip(TRAM_5, DayType.WEEKDAY, "09:05:00");
		Trip weekend0830 = f.trip(TRAM_5, DayType.WEEKEND, "08:30:00");
		Trip weekend0850 = f.trip(TRAM_5, DayType.WEEKEND, "08:50:00");

		f.arrived(tram0805, MON, "08:06:00"); // +1
		f.arrived(tram0805, TUE, "08:09:00"); // +4
		f.arrived(tram0825, MON, "08:27:00"); // +2
		f.arrived(tram0825, TUE, "08:35:00"); // +10
		f.arrived(tram0845, MON, "08:48:00"); // +3
		f.arrived(trolleybus0815, MON, "08:15:00"); // 0
		f.arrived(trolleybus0815, TUE, "08:16:00"); // +1
		f.arrived(trolleybus0815, WED, "08:17:00"); // +2
		f.arrived(tram0905, MON, "09:07:00"); // +2
		f.arrived(tram0905, TUE, "09:11:00"); // +6
		f.arrived(weekend0830, SAT, "08:29:00"); // -1
		f.arrived(weekend0830, SUN, "08:30:30"); // +0:30
		f.arrived(weekend0850, SAT, "08:55:00"); // +5
	}

	@Test
	void medianGivesTheTypicalExpectedTimeOfEveryTripFromItsOwnDays() {
		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN);

		// Only the trolleybus has 3 days; the trams have a value too, marked as few data.
		assertEquals(List.of(
				row(TRAM_5, "08:05:00", few(2, min(2.5)), "08:07:30"),
				row(TROLLEYBUS_5, "08:15:00", ok(3, min(1)), "08:16"),
				row(TRAM_5, "08:25:00", few(2, min(6)), "08:31"),
				row(TRAM_5, "08:45:00", few(1, min(3)), "08:48"),
				row(TRAM_5, "09:05:00", few(2, min(4)), "09:09")), summary(rows));
	}

	@Test
	void ninetiethPercentileGivesACautiousTimeThatDiffersFromTheMedian() {
		List<RealisticArrival> median = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN);
		List<RealisticArrival> cautious = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, PERCENTILE_90);

		// Nearest rank of each trip's own days: ceil(0.9 * 2) = 2nd of 2, ceil(0.9 * 3) = 3rd of 3.
		assertEquals(List.of(
				row(TRAM_5, "08:05:00", few(2, min(4)), "08:09"),
				row(TROLLEYBUS_5, "08:15:00", ok(3, min(2)), "08:17"),
				row(TRAM_5, "08:25:00", few(2, min(10)), "08:35"),
				row(TRAM_5, "08:45:00", few(1, min(3)), "08:48"),
				row(TRAM_5, "09:05:00", few(2, min(6)), "09:11")), summary(cautious));
		assertNotEquals(median.get(0).expected(), cautious.get(0).expected());
	}

	@Test
	void threeDaysMakeTheEstimateOk() {
		assertEquals(few(2, min(4)), weekdayRowAt("09:05:00").estimate());

		f.arrived(tram0905, WED, "09:09:00"); // +4

		// 2, 4, 6 -> median 4.
		RealisticArrival row = weekdayRowAt("09:05:00");
		assertEquals(ok(3, min(4)), row.estimate());
		assertEquals(Optional.of(LocalTime.of(9, 9)), row.expected());
	}

	@Test
	void tripIsNeverEstimatedFromOtherTripsOfItsHour() {
		f.trip(TRAM_5, DayType.WEEKDAY, "08:55:00"); // never seen

		// The hour 8 of tram 5 has 1, 2, 3, 4, 10 (median 3), but each trip keeps its own days.
		assertEquals(few(2, min(6)), weekdayRowAt("08:25:00").estimate());
		assertEquals(notEnough(0), weekdayRowAt("08:55:00").estimate());
		assertEquals(Optional.empty(), weekdayRowAt("08:55:00").expected());
	}

	@Test
	void tripWithANewTripIdInANewTimetableKeepsItsDays() {
		Trip old = f.trip(TRAM_5, DayType.WEEKDAY, "10:00:00");
		f.arrived(old, MON, "10:05:00"); // +5
		f.deactivate(old);
		Trip renewed = f.trip(TRAM_5, DayType.WEEKDAY, "10:00:00");
		f.arrived(renewed, TUE, "10:01:00"); // +1
		f.arrived(renewed, WED, "10:03:00"); // +3
		Trip other = f.trip(TRAM_5, DayType.WEEKDAY, "10:20:00");
		f.arrived(other, MON, "10:40:00"); // +20, the same hour but another trip

		// The trip: 5, 1, 3 -> 3; the other trip of the hour does not count.
		assertEquals(ok(3, min(3)), weekdayRowAt("10:00:00").estimate());
	}

	@Test
	void twoVehiclesOfTheSameTripOnOneDayCountAsOneDayWithTheFirstArrival() {
		// As tram 22: a short and a full trip at the same stop at the same time.
		Trip shortTrip = f.trip(TRAM_5, DayType.WEEKDAY, "11:00:00");
		Trip fullTrip = f.trip(TRAM_5, DayType.WEEKDAY, "11:00:00");
		f.arrived(shortTrip, MON, "11:01:00"); // +1, first
		f.arrived(fullTrip, MON, "11:09:00"); // +9
		f.arrived(fullTrip, TUE, "11:02:00"); // +2, first
		f.arrived(shortTrip, TUE, "11:05:00"); // +5
		f.arrived(shortTrip, WED, "11:03:00"); // +3

		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN).stream()
				.filter(r -> r.scheduled().equals(ServiceTime.parse("11:00:00")))
				.toList();

		// 1, 2, 3 -> 2; counting every arrival would give 5 observations and 3.
		assertEquals(2, rows.size());
		rows.forEach(r -> assertEquals(ok(3, min(2)), r.estimate()));
	}

	@Test
	void weekendHasItsOwnTrips() {
		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKEND, WEEK, MEDIAN);

		// -1 and +0:30 -> median −0:15, an early expected time.
		assertEquals(List.of(
				row(TRAM_5, "08:30:00", few(2, min(-0.25)), "08:29:45"),
				row(TRAM_5, "08:50:00", few(1, min(5)), "08:55")), summary(rows));
	}

	@Test
	void tripAfterMidnightKeepsItsDayTypeAndIsShownOnTheClock() {
		Stop night = f.stop("Нощна");
		Trip weekday = f.trip(TRAM_5, DayType.WEEKDAY, night, "25:05:00");
		Trip weekend = f.trip(TRAM_5, DayType.WEEKEND, night, "25:05:00");
		// The Friday trip runs after midnight, on Saturday by the calendar.
		f.arrived(weekday, MON, "25:06:00"); // +1
		f.arrived(weekday, TUE, "25:07:00"); // +2
		f.arrived(weekday, FRI, "25:08:00"); // +3
		f.arrived(weekend, SAT, "25:14:00"); // +9, must not mix with the weekday trip

		// 1, 2, 3 -> median 2; the expected time is on the clock: 25:05 + 2 = 01:07.
		assertEquals(List.of(row(TRAM_5, "25:05:00", ok(3, min(2)), "01:07")),
				summary(service.timetable(night.id(), DayType.WEEKDAY, WEEK, MEDIAN)));
		assertEquals(List.of(row(TRAM_5, "25:05:00", few(1, min(9)), "01:14")),
				summary(service.timetable(night.id(), DayType.WEEKEND, WEEK, MEDIAN)));
	}

	@Test
	void tripThatLeftTheTimetableHasNoRow() {
		Trip old = f.trip(TRAM_5, DayType.WEEKDAY, "08:35:00");
		f.arrived(old, MON, "08:55:00"); // +20
		f.deactivate(old);

		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN);

		assertEquals(List.of("08:05:00", "08:15:00", "08:25:00", "08:45:00", "09:05:00"),
				rows.stream().map(r -> r.scheduled().toString()).toList());
		assertEquals(few(2, min(2.5)), rows.get(0).estimate());
	}

	@Test
	void onlyTheObservationsAtThisStopCount() {
		Stop other = f.stop("Друга");
		Trip elsewhere = f.trip(TRAM_5, DayType.WEEKDAY, other, "08:05:00");
		f.arrived(elsewhere, WED, "08:35:00"); // +30 at another stop, the same line and time

		assertEquals(few(2, min(2.5)), weekdayRowAt("08:05:00").estimate());
		assertEquals(List.of(), service.timetable(f.stop.id() + 1000, DayType.WEEKDAY, WEEK, MEDIAN));
	}

	@Test
	void emptyPeriodGivesNotEnoughDataForEveryTrip() {
		DateRange nextWeek = new DateRange(MON.plusDays(7), SUN.plusDays(7));

		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKDAY, nextWeek, MEDIAN);

		assertEquals(5, rows.size());
		rows.forEach(r -> {
			assertEquals(notEnough(0), r.estimate());
			assertEquals(Optional.empty(), r.expected());
		});
	}

	@Test
	void tripWithoutAnyDaySaysWhyWhenTheDataCanTell() {
		Stop before = f.stop("Преди");
		Stop here = f.stop("Тук");
		Stop after = f.stop("След");
		Stop end = f.stop("Край");
		List<Stop> through = List.of(before, here, after, end);
		Trip silentHere = f.trip(TRAM_5, DayType.WEEKDAY, through, "12:00:00", "12:02:00", "12:04:00", "12:06:00");
		f.arrived(silentHere, 1, MON, "12:01:00"); // seen just before ...
		f.arrived(silentHere, 3, MON, "12:05:00"); // ... and just after, never here
		Trip seenFarther = f.trip(TRAM_5, DayType.WEEKDAY, List.of(before, here, after, end, f.stop("Далече")),
				"13:00:00", "13:02:00", "13:04:00", "13:06:00", "13:08:00");
		f.arrived(seenFarther, 4, MON, "13:07:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(here, after), "14:00:00", "14:02:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(before, here), "15:00:00", "15:02:00");
		f.trip(TRAM_5, DayType.WEEKDAY, through, "16:00:00", "16:02:00", "16:04:00", "16:06:00"); // never seen
		// Another line measured here does not tell anything about tram 5.
		Trip trolleybus = f.trip(TROLLEYBUS_5, DayType.WEEKDAY, List.of(here), "12:30:00");
		f.arrived(trolleybus, 1, MON, "12:31:00");

		List<RealisticArrival> rows = service.timetable(here.id(), DayType.WEEKDAY, WEEK, MEDIAN);

		assertEquals(Arrays.asList(NoDataReason.STOP_NOT_MEASURED, null, NoDataReason.MEASURED_ELSEWHERE,
				NoDataReason.FIRST_STOP, NoDataReason.LAST_STOP, null),
				rows.stream().map(RealisticArrival::noData).toList());
		assertEquals(notEnough(0), rows.get(0).estimate());

		// Once one trip of tram 5 is measured here, the stop sends positions: the silent trip only missed it.
		Trip measured = f.trip(TRAM_5, DayType.WEEKDAY, through, "17:00:00", "17:02:00", "17:04:00", "17:06:00");
		f.arrived(measured, 2, TUE, "17:03:00");
		assertEquals(NoDataReason.MEASURED_ELSEWHERE,
				service.timetable(here.id(), DayType.WEEKDAY, WEEK, MEDIAN).get(0).noData());
	}

	@Test
	void reasonIsOnlyForATripWithoutAnyDay() {
		RealisticArrival seen = new RealisticArrival(TRAM_5, null, ServiceTime.parse("08:00:00"), notEnough(0),
				NoDataReason.FIRST_STOP);
		assertEquals(NoDataReason.FIRST_STOP, seen.noData());
		assertThrows(IllegalArgumentException.class, () -> new RealisticArrival(TRAM_5, null,
				ServiceTime.parse("08:00:00"), few(1, min(2)), NoDataReason.FIRST_STOP));
	}

	@Test
	void expectedTimeWrapsAroundMidnightBothWays() {
		RealisticArrival early = new RealisticArrival(TRAM_5, null, ServiceTime.parse("00:00:30"), ok(3, min(-1)),
				null);
		RealisticArrival late = new RealisticArrival(TRAM_5, null, ServiceTime.parse("23:58:00"), few(1, min(5)), null);

		assertEquals(Optional.of(LocalTime.of(23, 59, 30)), early.expected());
		assertEquals(Optional.of(LocalTime.of(0, 3)), late.expected());
	}

	@Test
	void historyHasOneDayPerDateInDateOrderAndTheEstimateOfTheTrip() {
		f.arrived(tram0805, WED, "08:12:00"); // +7

		TripHistory median = service.history(f.stop.id(), TRAM_5, LocalTime.of(8, 5), DayType.WEEKDAY, WEEK, MEDIAN);
		TripHistory cautious = service.history(f.stop.id(), TRAM_5, LocalTime.of(8, 5), DayType.WEEKDAY, WEEK,
				PERCENTILE_90);

		assertEquals(List.of(day(MON, 1), day(TUE, 4), day(WED, 7)), days(median));
		assertEquals(ok(3, min(4)), median.estimate());
		assertEquals(ok(3, min(7)), cautious.estimate());
	}

	@Test
	void historyWithOneOrTwoDaysHasTheSameUncertainEstimateAsItsRow() {
		TripHistory history = service.history(f.stop.id(), TRAM_5, LocalTime.of(9, 5), DayType.WEEKDAY, WEEK, MEDIAN);

		assertEquals(List.of(day(MON, 2), day(TUE, 6)), days(history));
		assertEquals(few(2, min(4)), history.estimate());
		assertEquals(weekdayRowAt("09:05:00").estimate(), history.estimate());
	}

	@Test
	void historyFindsAnEarlyArrivalAndANightTripByItsClockTime() {
		Stop night = f.stop("Нощна");
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, night, "25:05:00");
		f.arrived(trip, FRI, "25:04:00"); // −1, on Saturday by the calendar

		TripHistory history = service.history(night.id(), TRAM_5, LocalTime.of(1, 5), DayType.WEEKDAY, WEEK, MEDIAN);

		assertEquals(List.of(day(FRI, -1)), days(history));
		assertEquals(few(1, min(-1)), history.estimate());
	}

	@Test
	void historyOfAnUnknownTripIsEmpty() {
		TripHistory history = service.history(f.stop.id(), TROLLEYBUS_5, LocalTime.of(8, 5), DayType.WEEKDAY, WEEK,
				MEDIAN);

		assertEquals(List.of(), history.days());
		assertEquals(notEnough(0), history.estimate());
	}

	private RealisticArrival weekdayRowAt(String scheduled) {
		return service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN).stream()
				.filter(r -> r.scheduled().equals(ServiceTime.parse(scheduled)))
				.findFirst()
				.orElseThrow();
	}

	/** What a passenger reads in a row: line, scheduled time, estimate and expected clock time. */
	private record Row(LineKey line, String scheduled, DelayEstimate estimate, Optional<LocalTime> expected) {
	}

	private static Row row(LineKey line, String scheduled, DelayEstimate estimate, String expected) {
		return new Row(line, scheduled, estimate, Optional.ofNullable(expected).map(LocalTime::parse));
	}

	private static List<Row> summary(List<RealisticArrival> rows) {
		return rows.stream()
				.map(r -> new Row(r.line(), r.scheduled().toString(), r.estimate(), r.expected()))
				.toList();
	}

	private record Day(LocalDate date, Duration delay) {
	}

	private static Day day(LocalDate date, double minutes) {
		return new Day(date, min(minutes));
	}

	private static List<Day> days(TripHistory history) {
		return history.days().stream().map(o -> new Day(o.serviceDate(), o.delay())).toList();
	}
}
