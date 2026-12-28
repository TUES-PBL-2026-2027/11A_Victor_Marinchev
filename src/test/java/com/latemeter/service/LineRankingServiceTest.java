package com.latemeter.service;

import static com.latemeter.service.AnalysisFixture.BUS_604;
import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.SAT;
import static com.latemeter.service.AnalysisFixture.SUN;
import static com.latemeter.service.AnalysisFixture.TRAM_11;
import static com.latemeter.service.AnalysisFixture.TRAM_5;
import static com.latemeter.service.AnalysisFixture.TROLLEYBUS_5;
import static com.latemeter.service.AnalysisFixture.TUE;
import static com.latemeter.service.AnalysisFixture.WED;
import static com.latemeter.service.AnalysisFixture.min;
import static com.latemeter.service.AnalysisFixture.notEnough;
import static com.latemeter.service.AnalysisFixture.ok;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Stop;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.MedianDelayEstimator;

class LineRankingServiceTest {

	private static final DateRange WEEK = new DateRange(MON, SUN);

	private final AnalysisFixture f = new AnalysisFixture();

	@Test
	void mostPunctualFirstAndLinesWithoutEnoughDataLastInConfiguredOrder() {
		Trip tram = f.trip(TRAM_5, DayType.WEEKDAY, "08:00:00");
		Trip trolleybus = f.trip(TROLLEYBUS_5, DayType.WEEKDAY, "09:00:00");
		Trip bus = f.trip(BUS_604, DayType.WEEKEND, "10:00:00");
		f.arrived(tram, MON, "07:56:00"); // -4 -> 4
		f.arrived(tram, TUE, "08:01:00"); // +1 -> 1
		f.arrived(tram, WED, "08:02:00"); // +2 -> 2
		f.arrived(trolleybus, MON, "09:03:00"); // +3 -> 3
		f.arrived(trolleybus, TUE, "09:03:00"); // +3 -> 3
		f.arrived(trolleybus, WED, "08:59:00"); // -1 -> 1
		f.arrived(trolleybus, MON.plusDays(3), "09:10:00"); // +10 -> 10
		f.arrived(bus, SAT, "10:01:00"); // only two
		f.arrived(bus, SUN, "09:59:00");

		List<RankedLine> ranking = service(TRAM_11, BUS_604, TROLLEYBUS_5, TRAM_5).rank(WEEK);

		// Tram 5: 1, 2, 4 -> 2. Trolleybus 5: 1, 3, 3, 10 -> (3 + 3) / 2 = 3.
		assertEquals(List.of(
				new RankedLine(TRAM_5, ok(3, min(2)), new Coverage(3, 3)),
				new RankedLine(TROLLEYBUS_5, ok(4, min(3)), new Coverage(4, 4)),
				new RankedLine(TRAM_11, notEnough(0), new Coverage(0, 0)),
				new RankedLine(BUS_604, notEnough(2), new Coverage(2, 2))), ranking);
	}

	@Test
	void earlyAndLateArrivalsDoNotCancelEachOtherOut() {
		Trip erratic = f.trip(TRAM_5, DayType.WEEKDAY, "08:00:00");
		Trip steady = f.trip(TRAM_11, DayType.WEEKDAY, "08:00:00");
		f.arrived(erratic, MON, "07:55:00"); // -5
		f.arrived(erratic, TUE, "08:05:00"); // +5
		f.arrived(erratic, WED, "08:00:00"); // 0
		f.arrived(erratic, MON.plusDays(3), "07:55:00"); // -5
		f.arrived(erratic, MON.plusDays(4), "08:05:00"); // +5
		f.arrived(steady, MON, "08:02:00");
		f.arrived(steady, TUE, "08:02:00");
		f.arrived(steady, WED, "08:02:00");

		List<RankedLine> ranking = service(TRAM_5, TRAM_11).rank(WEEK);

		// With the sign the median of tram 5 would be 0, and it would come first.
		// Without it: 0, 5, 5, 5, 5 -> 5.
		assertEquals(List.of(
				new RankedLine(TRAM_11, ok(3, min(2)), new Coverage(3, 3)),
				new RankedLine(TRAM_5, ok(5, min(5)), new Coverage(5, 5))), ranking);
	}

	@Test
	void coverageCountsTripRunsAndDaysNotObservations() {
		Stop a = f.stop("A");
		Stop b = f.stop("B");
		Trip first = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		Trip second = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:10:00", "08:15:00");
		f.arrived(first, 1, MON, "08:01:00");
		f.arrived(first, 2, MON, "08:06:00");
		f.arrived(second, 1, MON, "08:11:00");
		f.arrived(second, 2, MON, "08:16:00");
		f.arrived(first, 1, TUE, "08:01:00");

		RankedLine tram = service(TRAM_5).rank(WEEK).getFirst();

		// Five observations, from three runs (first on Monday and Tuesday, second on Monday) on two days.
		assertEquals(ok(5, min(1)), tram.absoluteDelay());
		assertEquals(new Coverage(3, 2), tram.coverage());
	}

	@Test
	void tiesKeepTheConfiguredOrder() {
		Trip tram = f.trip(TRAM_5, DayType.WEEKDAY, "08:00:00");
		Trip bus = f.trip(BUS_604, DayType.WEEKDAY, "08:00:00");
		for (Trip trip : List.of(tram, bus)) {
			f.arrived(trip, MON, "08:01:00");
			f.arrived(trip, TUE, "08:01:00");
			f.arrived(trip, WED, "08:01:00");
		}

		assertEquals(List.of(BUS_604, TRAM_5), lines(service(BUS_604, TRAM_5).rank(WEEK)));
		assertEquals(List.of(TRAM_5, BUS_604), lines(service(TRAM_5, BUS_604).rank(WEEK)));
	}

	@Test
	void onlyThePeriodCounts() {
		Trip tram = f.trip(TRAM_5, DayType.WEEKDAY, "08:00:00");
		f.arrived(tram, MON, "08:01:00");
		f.arrived(tram, TUE, "08:01:00");
		f.arrived(tram, WED, "08:01:00");
		f.arrived(tram, MON.minusDays(1), "08:30:00"); // the Sunday before

		assertEquals(List.of(new RankedLine(TRAM_5, ok(3, min(1)), new Coverage(3, 3))), service(TRAM_5).rank(WEEK));
		assertEquals(List.of(new RankedLine(TRAM_5, notEnough(0), new Coverage(0, 0))),
				service(TRAM_5).rank(new DateRange(SAT.plusDays(7), SUN.plusDays(7))));
	}

	private LineRankingService service(LineKey... trackedLines) {
		return new LineRankingService(List.of(trackedLines), f.observations, new MedianDelayEstimator());
	}

	private static List<LineKey> lines(List<RankedLine> ranking) {
		return ranking.stream().map(RankedLine::line).toList();
	}
}
