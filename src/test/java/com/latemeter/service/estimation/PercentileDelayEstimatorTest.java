package com.latemeter.service.estimation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PercentileDelayEstimatorTest {

	/** 1, 2, ..., 10 минути, разбъркани. */
	private static final List<Duration> ONE_TO_TEN = List.of(min(7), min(2), min(10), min(1), min(5),
			min(9), min(3), min(8), min(6), min(4));

	@Test
	void ninetiethPercentileOfKnownList() {
		// Най-близък ранг: ceil(0.90 * 10) = 9-ият елемент, т.е. 9 минути;
		// 9 от 10 курса са закъснели с не повече от толкова.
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
		assertEquals("Перцентилът трябва да е между 0 и 100, а е " + percentile, e.getMessage());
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
