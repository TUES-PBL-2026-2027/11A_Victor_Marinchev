package com.latemeter.service.estimation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PercentileDelayEstimatorTest {

	/** 1, 2, ..., 10 minutes, shuffled. */
	private static final List<Duration> ONE_TO_TEN = List.of(min(7), min(2), min(10), min(1), min(5),
			min(9), min(3), min(8), min(6), min(4));

	@Test
	void ninetiethPercentileOfKnownList() {
		// Nearest rank: ceil(0.90 * 10) = the 9th element, i.e. 9 minutes;
		// 9 out of 10 trips were late by no more than that.
		assertEquals(min(9), new PercentileDelayEstimator(90).estimate(ONE_TO_TEN));
	}

	@Test
	void boundariesGiveSmallestAndLargest() {
		assertEquals(min(1), new PercentileDelayEstimator(0).estimate(ONE_TO_TEN));
		assertEquals(min(10), new PercentileDelayEstimator(100).estimate(ONE_TO_TEN));
	}

	@Test
	void singleElementIsTheResult() {
		assertEquals(min(4), new PercentileDelayEstimator(90).estimate(List.of(min(4))));
	}

	@ParameterizedTest
	@ValueSource(doubles = { -1, -0.1, 100.1, 200, Double.NaN })
	void percentileOutsideZeroToHundredIsRejectedInConstructor(double percentile) {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> new PercentileDelayEstimator(percentile));
		assertEquals("Percentile must be between 0 and 100, but was " + percentile, e.getMessage());
	}

	@Test
	void emptyListIsRejected() {
		DelayEstimator estimator = new PercentileDelayEstimator(90);

		assertThrows(IllegalArgumentException.class, () -> estimator.estimate(List.of()));
	}

	private static Duration min(long minutes) {
		return Duration.ofMinutes(minutes);
	}
}
