package com.latemeter.service;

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

class SegmentDelayServiceTest {

	private static final DateRange WEEK = new DateRange(MON, SUN);

	private final AnalysisFixture f = new AnalysisFixture();
	private final SegmentDelayService service = new SegmentDelayService(f.trips, f.stopTimes, f.stops,
			f.observations, new MedianDelayEstimator());

	private final Stop a = f.stop("A");
	private final Stop b = f.stop("B");
	private final Stop c = f.stop("C");
	private final Stop d = f.stop("D");

	@Test
	void addedDelayIsTheDelayAtAStopMinusTheDelayAtThePreviousOne() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:00:00", "08:05:00", "08:10:00");
		// A, B, C on three days. Delays: Mon 1, 2, 1.5; Tue 0, 2, 2; Wed 1, 5, 5.5 minutes.
		arrived(trip, MON, "08:01:00", "08:07:00", "08:11:30");
		arrived(trip, TUE, "08:00:00", "08:07:00", "08:12:00");
		arrived(trip, WED, "08:01:00", "08:10:00", "08:15:30");

		RouteDirection route = weekday().directions().getFirst();

		// A→B: 1, 2, 4 -> median 2:00. B→C: -0:30, 0, +0:30 -> median 0, the line gains time on Monday.
		assertEquals(ok(3, min(2)), hour(route, 0, 8));
		assertEquals(ok(3, min(0)), hour(route, 1, 8));
		assertEquals(notEnough(0), hour(route, 0, 9));
		// One trip on three days: each run gives one added delay per segment.
		assertEquals(new Coverage(3, 3), route.segments().get(0).hours().get(8).coverage());
	}

	@Test
	void segmentsJoinNeighbouringStopsOfTheRouteWithAllTwentyFourHours() {
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:00:00", "08:05:00", "08:10:00");

		RouteDirection route = weekday().directions().getFirst();

		assertEquals(List.of(a, b, c), route.stops());
		assertEquals(List.of(a, b), List.of(route.segments().get(0).from(), route.segments().get(0).to()));
		assertEquals(List.of(b, c), List.of(route.segments().get(1).from(), route.segments().get(1).to()));
		for (SegmentDelay segment : route.segments()) {
			assertEquals(24, segment.hours().size());
			for (int hour = 0; hour < 24; hour++) {
				assertEquals(new HourlyDelay(hour, notEnough(0), Coverage.NONE), segment.hours().get(hour));
			}
		}
	}

	@Test
	void stopThatWasNotSeenLeavesOutBothItsSegments() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:00:00", "08:05:00", "08:10:00");
		for (LocalDate day : List.of(MON, TUE, WED)) {
			f.arrived(trip, 1, day, "08:01:00");
			f.arrived(trip, 3, day, "08:12:00");
		}

		RouteDirection route = weekday().directions().getFirst();

		// The time from A to C cannot be given to one of its two segments.
		assertEquals(notEnough(0), hour(route, 0, 8));
		assertEquals(notEnough(0), hour(route, 1, 8));
	}

	@Test
	void needsThreeObservationsAndKeepsTheCountWithout() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		arrived(trip, MON, "08:01:00", "08:07:00");
		arrived(trip, TUE, "08:01:00", "08:08:00");

		assertEquals(notEnough(2), hour(weekday().directions().getFirst(), 0, 8));
	}

	@Test
	void hourIsTheScheduledHourOfArrivalAtTheEndOfTheSegment() {
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:58:00", "09:03:00");
		for (LocalDate day : List.of(MON, TUE, WED)) {
			arrived(trip, day, "08:58:00", "09:04:00");
		}

		RouteDirection route = weekday().directions().getFirst();

		assertEquals(ok(3, min(1)), hour(route, 0, 9));
		assertEquals(notEnough(0), hour(route, 0, 8));
	}

	@Test
	void tripAfterMidnightIsInHourOne() {
		Trip night = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "24:58:00", "25:03:00");
		for (LocalDate day : List.of(MON, TUE, WED)) {
			arrived(night, day, "24:59:00", "25:05:00");
		}

		assertEquals(ok(3, min(1)), hour(weekday().directions().getFirst(), 0, 1));
	}

	@Test
	void routeIsTheMostFrequentVariantAndTheOtherDirectionEndsElsewhere() {
		for (int i = 0; i < 3; i++) {
			f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c, d), "08:00:00", "08:05:00", "08:10:00", "08:15:00");
		}
		// Shorter trips that end at D, as the full one, are not the other direction.
		for (int i = 0; i < 2; i++) {
			f.trip(TRAM_5, DayType.WEEKDAY, List.of(b, c, d), "09:05:00", "09:10:00", "09:15:00");
		}
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(d, c, b, a), "10:00:00", "10:05:00", "10:10:00", "10:15:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(d, c, b, a), "11:00:00", "11:05:00", "11:10:00", "11:15:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(d, c), "12:00:00", "12:05:00");

		List<RouteDirection> directions = weekday().directions();

		assertEquals(2, directions.size());
		assertEquals(List.of(a, b, c, d), directions.get(0).stops());
		assertEquals(3, directions.get(0).trips());
		assertEquals(List.of(d, c, b, a), directions.get(1).stops());
		assertEquals(2, directions.get(1).trips());
		// The routes for choosing a stop are the same directions, without the delays.
		assertEquals(List.of(new LineRoute(3, List.of(a, b, c, d)), new LineRoute(2, List.of(d, c, b, a))),
				service.routes(TRAM_5, DayType.WEEKDAY));
	}

	@Test
	void routesNeedNoObservations() {
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:00:00", "08:05:00", "08:10:00");

		assertEquals(List.of(new LineRoute(1, List.of(a, b, c))), service.routes(TRAM_5, DayType.WEEKDAY));
		assertEquals(List.of(), service.routes(TRAM_5, DayType.WEEKEND));
		assertEquals(List.of(), service.routes(TROLLEYBUS_5, DayType.WEEKDAY));
	}

	@Test
	void onATieTheVariantOfTheEarlierTripComesFirst() {
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(c, b, a), "10:00:00", "10:05:00", "10:10:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:00:00", "08:05:00", "08:10:00");

		assertEquals(List.of(List.of(c, b, a), List.of(a, b, c)),
				weekday().directions().stream().map(RouteDirection::stops).toList());
	}

	@Test
	void loopLineHasOneDirection() {
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c, a), "08:00:00", "08:05:00", "08:10:00", "08:15:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(b, c, a), "09:05:00", "09:10:00", "09:15:00");

		List<RouteDirection> directions = weekday().directions();

		assertEquals(1, directions.size());
		assertEquals(List.of(a, b, c, a), directions.getFirst().stops());
	}

	@Test
	void lineWithoutActiveTripsOfTheDayTypeHasNoRoute() {
		f.trip(TRAM_5, DayType.WEEKEND, List.of(a, b), "08:00:00", "08:05:00");
		Trip old = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		f.deactivate(old);

		assertTrue(weekday().directions().isEmpty());
		assertEquals(TRAM_5, weekday().line());
		assertEquals(List.of(a, b), service.segments(TRAM_5, DayType.WEEKEND, WEEK).directions().getFirst().stops());
	}

	@Test
	void shorterAndInactiveTripsThroughTheSameStopsCount() {
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:00:00", "08:05:00", "08:10:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "09:00:00", "09:05:00", "09:10:00");
		Trip shorter = f.trip(TRAM_5, DayType.WEEKDAY, List.of(b, c), "08:20:00", "08:25:00");
		Trip old = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c), "08:30:00", "08:35:00", "08:40:00");
		arrived(shorter, MON, "08:20:00", "08:26:00"); // +1:00
		arrived(shorter, TUE, "08:20:00", "08:27:00"); // +2:00
		arrived(old, MON, "08:30:00", "08:35:00", "08:43:00"); // B→C +3:00
		f.deactivate(old);

		// 1, 2, 3 -> median 2:00; the route is still the full one of the active trips.
		RouteDirection route = weekday().directions().getFirst();
		assertEquals(List.of(a, b, c), route.stops());
		assertEquals(ok(3, min(2)), hour(route, 1, 8));
	}

	@Test
	void onlyTripsOfTheDayTypeTheLineAndThePeriodCount() {
		Trip weekday = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		Trip weekend = f.trip(TRAM_5, DayType.WEEKEND, List.of(a, b), "08:00:00", "08:05:00");
		Trip trolleybus = f.trip(TROLLEYBUS_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		arrived(weekday, MON, "08:00:00", "08:06:00"); // +1:00
		arrived(weekday, TUE, "08:00:00", "08:06:00"); // +1:00
		arrived(weekday, WED, "08:00:00", "08:08:00"); // +3:00
		arrived(weekday, SUN.plusDays(1), "08:00:00", "08:25:00"); // outside the period
		arrived(weekend, SAT, "08:00:00", "08:25:00"); // a weekend trip
		arrived(trolleybus, MON, "08:00:00", "08:25:00"); // another line with the same number

		// 1, 1, 3 -> median 1:00; any of the others would make it 2:00.
		assertEquals(ok(3, min(1)), hour(weekday().directions().getFirst(), 0, 8));
	}

	private LineSegments weekday() {
		return service.segments(TRAM_5, DayType.WEEKDAY, WEEK);
	}

	private static DelayEstimate hour(RouteDirection route, int segment, int hour) {
		return route.segments().get(segment).hours().get(hour).estimate();
	}

	/** @param clocks the arrival at stop sequences 1, 2, 3, ... */
	private void arrived(Trip trip, LocalDate serviceDate, String... clocks) {
		for (int i = 0; i < clocks.length; i++) {
			f.arrived(trip, i + 1, serviceDate, clocks[i]);
		}
	}
}
