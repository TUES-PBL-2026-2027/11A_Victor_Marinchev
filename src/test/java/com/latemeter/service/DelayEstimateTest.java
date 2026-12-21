package com.latemeter.service;

import static com.latemeter.service.AnalysisFixture.min;
import static com.latemeter.service.AnalysisFixture.notEnough;
import static com.latemeter.service.AnalysisFixture.ok;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.latemeter.service.estimation.MedianDelayEstimator;

class DelayEstimateTest {

	private final MedianDelayEstimator median = new MedianDelayEstimator();

	@Test
	void belowTheMinimumIsNotEnoughDataWithTheCount() {
		assertEquals(notEnough(2), DelayEstimate.of(List.of(min(1), min(3)), 3, median));
		assertEquals(ok(3, min(3)), DelayEstimate.of(List.of(min(1), min(3), min(9)), 3, median));
	}

	@Test
	void noDelaysAreNeverPassedToTheEstimator() {
		// The estimators reject an empty list; a minimum of 0 must not reach them.
		assertEquals(notEnough(0), DelayEstimate.of(List.of(), 0, median));
	}

	@Test
	void statusAndDelayMustAgree() {
		assertThrows(IllegalArgumentException.class, () -> new DelayEstimate(EstimateStatus.OK, 3, null));
		assertThrows(IllegalArgumentException.class,
				() -> new DelayEstimate(EstimateStatus.NOT_ENOUGH_DATA, 1, min(1)));
		assertThrows(IllegalArgumentException.class, () -> new DelayEstimate(EstimateStatus.OK, -1, min(1)));
	}
}
