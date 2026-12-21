package com.latemeter.service;

import static com.latemeter.service.AnalysisFixture.FRI;
import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.SAT;
import static com.latemeter.service.AnalysisFixture.SUN;
import static com.latemeter.service.AnalysisFixture.TRAM_5;
import static com.latemeter.service.AnalysisFixture.TROLLEYBUS_5;
import static com.latemeter.service.AnalysisFixture.TUE;
import static com.latemeter.service.AnalysisFixture.WED;
import static com.latemeter.service.AnalysisFixture.min;
import static com.latemeter.service.AnalysisFixture.notEnough;
import static com.latemeter.service.AnalysisFixture.ok;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.LocalTime;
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

	private Trip tram0905;

	/**
	 * Weekday, hour 8, tram 5: delays 1, 4, 2, 10, 3 -> sorted 1, 2, 3, 4, 10.
	 * Weekday, hour 8, trolleybus 5: 0, 1, 2. Weekday, hour 9, tram 5: 2 and 6 only.
	 * Weekend, hour 8, tram 5: -1, 0:30, 5.
	 */
	@BeforeEach
	void morningAtTheStop() {
		Trip tram0805 = f.trip(TRAM_5, DayType.WEEKDAY, "08:05:00");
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
	void medianGivesTheTypicalExpectedTimeOfEveryTrip() {
		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN);

		// Tram hour 8: median of 1, 2, 3, 4, 10 is 3. Trolleybus: median of 0, 1, 2 is 1.
		assertEquals(List.of(
				row(TRAM_5, "08:05:00", ok(5, min(3)), "08:08"),
				row(TROLLEYBUS_5, "08:15:00", ok(3, min(1)), "08:16"),
				row(TRAM_5, "08:25:00", ok(5, min(3)), "08:28"),
				row(TRAM_5, "08:45:00", ok(5, min(3)), "08:48"),
				row(TRAM_5, "09:05:00", notEnough(2), null)), summary(rows));
	}

	@Test
	void ninetiethPercentileGivesACautiousTimeThatDiffersFromTheMedian() {
		List<RealisticArrival> median = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN);
		List<RealisticArrival> cautious = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, PERCENTILE_90);

		// Nearest rank: tram ceil(0.9 * 5) = 5th of 1, 2, 3, 4, 10 = 10; trolleybus ceil(0.9 * 3) = 3rd = 2.
		assertEquals(List.of(
				row(TRAM_5, "08:05:00", ok(5, min(10)), "08:15"),
				row(TROLLEYBUS_5, "08:15:00", ok(3, min(2)), "08:17"),
				row(TRAM_5, "08:25:00", ok(5, min(10)), "08:35"),
				row(TRAM_5, "08:45:00", ok(5, min(10)), "08:55"),
				row(TRAM_5, "09:05:00", notEnough(2), null)), summary(cautious));
		assertNotEquals(median.get(0).expected(), cautious.get(0).expected());
	}

	@Test
	void needsAtLeastThreeObservations() {
		assertEquals(notEnough(2), weekdayRowAt("09:05:00").estimate());

		f.arrived(tram0905, WED, "09:09:00"); // +4

		// 2, 4, 6 -> median 4.
		RealisticArrival row = weekdayRowAt("09:05:00");
		assertEquals(ok(3, min(4)), row.estimate());
		assertEquals(Optional.of(LocalTime.of(9, 9)), row.expected());
	}

	@Test
	void weekendHasItsOwnGroups() {
		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKEND, WEEK, MEDIAN);

		// -1, 0:30, 5 -> median 0:30; with the weekday delays it would be 3.
		assertEquals(List.of(
				row(TRAM_5, "08:30:00", ok(3, min(0.5)), "08:30:30"),
				row(TRAM_5, "08:50:00", ok(3, min(0.5)), "08:50:30")), summary(rows));
	}

	@Test
	void tripAfterMidnightIsInHourOneOfItsOwnDayType() {
		Stop night = f.stop("Нощна");
		Trip first = f.trip(TRAM_5, DayType.WEEKDAY, night, "25:05:00");
		Trip second = f.trip(TRAM_5, DayType.WEEKDAY, night, "25:20:00");
		Trip third = f.trip(TRAM_5, DayType.WEEKDAY, night, "25:40:00");
		Trip saturdayNight = f.trip(TRAM_5, DayType.WEEKEND, night, "25:30:00");
		// The Friday trips run after midnight, on Saturday by the calendar.
		f.arrived(first, FRI, "25:06:00"); // +1
		f.arrived(second, FRI, "25:22:00"); // +2
		f.arrived(third, FRI, "25:43:00"); // +3
		f.arrived(saturdayNight, SAT, "25:39:00"); // +9, must not mix with the weekday trips

		List<RealisticArrival> weekday = service.timetable(night.id(), DayType.WEEKDAY, WEEK, MEDIAN);

		// 1, 2, 3 -> median 2; the expected time is on the clock: 25:05 + 2 = 01:07.
		assertEquals(List.of(
				row(TRAM_5, "25:05:00", ok(3, min(2)), "01:07"),
				row(TRAM_5, "25:20:00", ok(3, min(2)), "01:22"),
				row(TRAM_5, "25:40:00", ok(3, min(2)), "01:42")), summary(weekday));
		assertEquals(List.of(row(TRAM_5, "25:30:00", notEnough(1), null)),
				summary(service.timetable(night.id(), DayType.WEEKEND, WEEK, MEDIAN)));
	}

	@Test
	void tripThatLeftTheTimetableHasNoRowButItsObservationsCount() {
		Trip old = f.trip(TRAM_5, DayType.WEEKDAY, "08:35:00");
		f.arrived(old, MON, "08:55:00"); // +20
		f.deactivate(old);

		List<RealisticArrival> rows = service.timetable(f.stop.id(), DayType.WEEKDAY, WEEK, MEDIAN);

		// 1, 2, 3, 4, 10, 20 -> median (3 + 4) / 2 = 3:30.
		assertEquals(List.of("08:05:00", "08:15:00", "08:25:00", "08:45:00", "09:05:00"),
				rows.stream().map(r -> r.scheduled().toString()).toList());
		assertEquals(ok(6, min(3.5)), rows.get(0).estimate());
	}

	@Test
	void onlyTheObservationsAtThisStopCount() {
		Stop other = f.stop("Друга");
		Trip elsewhere = f.trip(TRAM_5, DayType.WEEKDAY, other, "08:10:00");
		f.arrived(elsewhere, MON, "08:40:00"); // +30 at another stop

		assertEquals(ok(5, min(3)), weekdayRowAt("08:05:00").estimate());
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
	void expectedTimeWrapsAroundMidnightBothWays() {
		RealisticArrival early = new RealisticArrival(TRAM_5, null, ServiceTime.parse("00:00:30"), ok(3, min(-1)));
		RealisticArrival late = new RealisticArrival(TRAM_5, null, ServiceTime.parse("23:58:00"), ok(3, min(5)));

		assertEquals(Optional.of(LocalTime.of(23, 59, 30)), early.expected());
		assertEquals(Optional.of(LocalTime.of(0, 3)), late.expected());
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
		return new Row(line, scheduled, estimate,
				Optional.ofNullable(expected).map(LocalTime::parse));
	}

	private static List<Row> summary(List<RealisticArrival> rows) {
		return rows.stream()
				.map(r -> new Row(r.line(), r.scheduled().toString(), r.estimate(), r.expected()))
				.toList();
	}
}
