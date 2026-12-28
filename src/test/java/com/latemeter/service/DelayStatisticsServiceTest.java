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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.Stop;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.MedianDelayEstimator;

class DelayStatisticsServiceTest {

	private static final DateRange WEEK = new DateRange(MON, SUN);
	private static final LocalDate THU = MON.plusDays(3);

	private final AnalysisFixture f = new AnalysisFixture();
	private final DelayStatisticsService service = new DelayStatisticsService(f.observations, f.trips,
			new MedianDelayEstimator());

	@Test
	void medianAndCountForEveryScheduledHour() {
		Trip at0810 = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		Trip at0840 = f.trip(TRAM_5, DayType.WEEKDAY, "08:40:00");
		Trip at0915 = f.trip(TRAM_5, DayType.WEEKDAY, "09:15:00");
		f.arrived(at0810, MON, "08:12:00"); // +2:00
		f.arrived(at0810, TUE, "08:15:00"); // +5:00
		f.arrived(at0840, MON, "08:41:00"); // +1:00
		f.arrived(at0915, MON, "09:14:00"); // -1:00, early
		f.arrived(at0915, TUE, "09:18:00"); // +3:00
		f.arrived(at0915, WED, "09:17:00"); // +2:00
		f.arrived(at0915, THU, "09:21:00"); // +6:00

		List<HourlyDelay> weekday = service.lineStatistics(TRAM_5, WEEK).hours(DayType.WEEKDAY);

		// Hour 8: 1, 2, 5 -> median 2:00. Hour 9: -1, 2, 3, 6 -> median (2 + 3) / 2 = 2:30.
		assertEquals(ok(3, min(2)), weekday.get(8).estimate());
		assertEquals(ok(4, min(2.5)), weekday.get(9).estimate());
		// Hour 8: two trips on Monday and one on Tuesday; hour 9: one trip on four days.
		assertEquals(new Coverage(3, 2), weekday.get(8).coverage());
		assertEquals(new Coverage(4, 4), weekday.get(9).coverage());
	}

	@Test
	void oneTripAtManyStopsIsManyObservationsButOneTripOnOneDay() {
		Stop a = f.stop("A");
		Stop b = f.stop("B");
		Stop c = f.stop("C");
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:10:00", "08:20:00", "08:30:00");
		f.arrived(trip, 1, MON, "08:20:00");
		f.arrived(trip, 2, MON, "08:31:00");
		f.arrived(trip, 3, MON, "08:42:00");

		HourlyDelay hour = service.lineStatistics(TRAM_5, WEEK).hours(DayType.WEEKDAY).get(8);

		// Enough observations for the minimum, but all from one late trip.
		assertEquals(ok(3, min(11)), hour.estimate());
		assertEquals(new Coverage(1, 1), hour.coverage());
	}

	@Test
	void needsAtLeastThreeObservationsAndKeepsTheCountWithout() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		assertEquals(notEnough(0), weekdayHour(8));

		f.arrived(trip, MON, "08:11:00"); // +1:00
		assertEquals(notEnough(1), weekdayHour(8));

		f.arrived(trip, TUE, "08:19:00"); // +9:00
		assertEquals(notEnough(2), weekdayHour(8));

		f.arrived(trip, WED, "08:14:00"); // +4:00
		// 1, 4, 9 -> median 4:00.
		assertEquals(ok(3, min(4)), weekdayHour(8));
	}

	@Test
	void alwaysAllTwentyFourHoursForBothDayTypes() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		f.arrived(trip, MON, "08:13:30"); // +3:30
		f.arrived(trip, TUE, "08:13:30"); // +3:30
		f.arrived(trip, WED, "08:13:30"); // +3:30

		LineStatistics statistics = service.lineStatistics(TRAM_5, WEEK);

		for (DayType dayType : DayType.values()) {
			List<HourlyDelay> hours = statistics.hours(dayType);
			assertEquals(24, hours.size());
			for (int hour = 0; hour < 24; hour++) {
				assertEquals(hour, hours.get(hour).hour());
			}
		}
		assertEquals(ok(3, min(3.5)), statistics.hours(DayType.WEEKDAY).get(8).estimate());
		assertEquals(notEnough(0), statistics.hours(DayType.WEEKDAY).get(7).estimate());
		assertEquals(notEnough(0), statistics.hours(DayType.WEEKEND).get(8).estimate());
		assertEquals(List.of(DayType.WEEKDAY, DayType.WEEKEND), List.copyOf(statistics.byDayType().keySet()));
	}

	@Test
	void weekdayAndWeekendAreSeparate() {
		Trip weekday = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		Trip weekend = f.trip(TRAM_5, DayType.WEEKEND, "08:20:00");
		Trip laterWeekend = f.trip(TRAM_5, DayType.WEEKEND, "08:40:00");
		f.arrived(weekday, MON, "08:11:00"); // +1:00
		f.arrived(weekday, TUE, "08:13:00"); // +3:00
		f.arrived(weekday, WED, "08:15:00"); // +5:00
		f.arrived(weekend, SAT, "08:27:00"); // +7:00
		f.arrived(weekend, SUN, "08:29:00"); // +9:00
		f.arrived(laterWeekend, SAT, "08:51:00"); // +11:00

		LineStatistics statistics = service.lineStatistics(TRAM_5, WEEK);

		// Mixed together they would give (5 + 7) / 2 = 6:00 for both.
		assertEquals(ok(3, min(3)), statistics.hours(DayType.WEEKDAY).get(8).estimate());
		assertEquals(ok(3, min(9)), statistics.hours(DayType.WEEKEND).get(8).estimate());
	}

	@Test
	void dayTypeComesFromTheTripNotFromTheDate() {
		// A weekend service also runs on holidays: Thursday 24 and Friday 25 December.
		Trip holiday = f.trip(TRAM_5, DayType.WEEKEND, "10:00:00");
		f.arrived(holiday, MON.plusDays(10), "10:04:00"); // +4:00, Thursday
		f.arrived(holiday, MON.plusDays(11), "10:02:00"); // +2:00, Friday
		f.arrived(holiday, MON.plusDays(12), "10:06:00"); // +6:00, Saturday

		LineStatistics statistics = service.lineStatistics(TRAM_5, new DateRange(MON, MON.plusDays(13)));

		// 2, 4, 6 -> median 4:00, all in WEEKEND.
		assertEquals(ok(3, min(4)), statistics.hours(DayType.WEEKEND).get(10).estimate());
		assertEquals(notEnough(0), statistics.hours(DayType.WEEKDAY).get(10).estimate());
	}

	@Test
	void tripAfterMidnightIsInHourOneButKeepsTheDayTypeOfItsTrip() {
		// The weekday trip at 25:10 runs at 01:10 on the next calendar day; on Friday that is Saturday.
		Trip night = f.trip(TRAM_5, DayType.WEEKDAY, "25:10:00");
		f.arrived(night, WED, "25:13:00"); // +3:00
		f.arrived(night, THU, "25:11:00"); // +1:00
		f.arrived(night, FRI, "25:15:00"); // +5:00, 01:15 on Saturday

		LineStatistics statistics = service.lineStatistics(TRAM_5, WEEK);

		// 1, 3, 5 -> median 3:00.
		assertEquals(ok(3, min(3)), statistics.hours(DayType.WEEKDAY).get(1).estimate());
		assertEquals(notEnough(0), statistics.hours(DayType.WEEKEND).get(1).estimate());
	}

	@Test
	void onlyTheRequestedLineAndPeriodCount() {
		Trip tram = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		Trip trolleybus = f.trip(TROLLEYBUS_5, DayType.WEEKDAY, "08:15:00");
		f.arrived(tram, MON, "08:12:00"); // +2:00
		f.arrived(tram, TUE, "08:12:00"); // +2:00
		f.arrived(tram, WED, "08:14:00"); // +4:00
		f.arrived(tram, THU, "08:40:00"); // +30:00, outside the period
		f.arrived(trolleybus, MON, "08:35:00"); // +20:00, another line with the same number

		// 2, 2, 4 -> median 2:00; with either extra delay it would be 3:00.
		assertEquals(ok(3, min(2)),
				service.lineStatistics(TRAM_5, new DateRange(MON, WED)).hours(DayType.WEEKDAY).get(8).estimate());
	}

	@Test
	void tripThatLeftTheTimetableStillCounts() {
		Trip old = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		f.arrived(old, MON, "08:16:00"); // +6:00
		f.arrived(old, TUE, "08:16:00"); // +6:00
		f.arrived(old, WED, "08:16:00"); // +6:00
		f.deactivate(old);

		assertEquals(ok(3, min(6)), weekdayHour(8));
	}

	@Test
	void emptyPeriodGivesNotEnoughDataForEveryHour() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, "08:10:00");
		f.arrived(trip, MON, "08:12:00");
		f.arrived(trip, TUE, "08:12:00");
		f.arrived(trip, WED, "08:12:00");

		LineStatistics statistics = service.lineStatistics(TRAM_5, new DateRange(SAT.plusDays(7), SUN.plusDays(7)));

		for (DayType dayType : DayType.values()) {
			assertTrue(statistics.hours(dayType).stream()
					.allMatch(h -> h.estimate().equals(notEnough(0)) && h.coverage().equals(new Coverage(0, 0))));
		}
	}

	private DelayEstimate weekdayHour(int hour) {
		return service.lineStatistics(TRAM_5, WEEK).hours(DayType.WEEKDAY).get(hour).estimate();
	}
}
