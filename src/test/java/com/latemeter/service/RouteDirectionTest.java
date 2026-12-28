package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.latemeter.model.Stop;

class RouteDirectionTest {

	private final Stop a = stop(1, "A");
	private final Stop b = stop(2, "B");
	private final Stop c = stop(3, "C");
	private final Stop d = stop(4, "D");

	@Test
	void segmentsCoverTheRouteFromTheFirstStopToTheLast() {
		List<SegmentDelay> segments = List.of(neighbours(a, b), new SegmentDelay(b, c, d, List.of()));

		assertEquals(segments, new RouteDirection(1, List.of(a, b, c, d), segments).segments());
	}

	@Test
	void segmentsThatDoNotFollowTheRouteAreRejected() {
		List<Stop> route = List.of(a, b, c, d);

		// A gap, a wrong stop in between, and a route that is not covered to its end.
		assertThrows(IllegalArgumentException.class, () -> new RouteDirection(1, route,
				List.of(neighbours(a, b), neighbours(c, d))));
		assertThrows(IllegalArgumentException.class, () -> new RouteDirection(1, route,
				List.of(new SegmentDelay(a, d, c, List.of()), neighbours(c, d))));
		assertThrows(IllegalArgumentException.class, () -> new RouteDirection(1, route,
				List.of(neighbours(a, b), neighbours(b, c))));
	}

	private static SegmentDelay neighbours(Stop from, Stop to) {
		return new SegmentDelay(from, null, to, List.of());
	}

	private static Stop stop(int id, String name) {
		return new Stop(id, name, null, name, 42.7, 23.3);
	}
}
