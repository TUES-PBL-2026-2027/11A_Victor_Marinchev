package com.latemeter.service.estimation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

class MedianDelayEstimatorTest {

	private final DelayEstimator estimator = new MedianDelayEstimator();

	@Test
	void singleElementIsTheMedian() {
		assertEquals(min(4), estimator.estimate(List.of(min(4))));
	}

	@Test
	void oddCountGivesMiddleElement() {
		// Несортиран вход и едно голямо закъснение, което не трябва да мести медианата.
		assertEquals(min(3), estimator.estimate(List.of(min(40), min(1), min(3), Duration.ofMinutes(-1), min(5))));
	}

	@Test
	void evenCountGivesAverageOfTheTwoMiddleElements() {
		assertEquals(Duration.ofSeconds(150), estimator.estimate(List.of(min(10), min(1), min(3), min(2))));
	}

	@Test
	void emptyListIsRejected() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> estimator.estimate(List.of()));
		assertEquals("Няма закъснения, от които да се изчисли медиана", e.getMessage());
	}

	private static Duration min(long minutes) {
		return Duration.ofMinutes(minutes);
	}
}
