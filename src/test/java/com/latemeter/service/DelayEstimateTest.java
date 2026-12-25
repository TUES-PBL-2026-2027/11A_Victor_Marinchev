package com.latemeter.service;

import static com.latemeter.service.AnalysisFixture.few;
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
		// The minimum agreed for every use case.
		assertEquals(3, DelayEstimate.MINIMUM_OBSERVATIONS);
		assertEquals(notEnough(2), DelayEstimate.of(List.of(min(1), min(3)), median));
		assertEquals(ok(3, min(3)), DelayEstimate.of(List.of(min(1), min(3), min(9)), median));
	}

	@Test
	void noDelaysAreNeverPassedToTheEstimator() {
		// The estimators reject an empty list.
		assertEquals(notEnough(0), DelayEstimate.of(List.of(), median));
		assertEquals(notEnough(0), DelayEstimate.allowingFew(List.of(), median));
	}

	@Test
	void allowingFewGivesAValueBelowTheMinimumMarkedAsFewData() {
		assertEquals(notEnough(0), DelayEstimate.allowingFew(List.of(), median));
		assertEquals(few(1, min(5)), DelayEstimate.allowingFew(List.of(min(5)), median));
		assertEquals(few(2, min(2)), DelayEstimate.allowingFew(List.of(min(1), min(3)), median));
		assertEquals(ok(3, min(3)), DelayEstimate.allowingFew(List.of(min(1), min(3), min(9)), median));
	}

	@Test
	void statusAndDelayMustAgree() {
		assertThrows(IllegalArgumentException.class, () -> new DelayEstimate(EstimateStatus.OK, 3, null));
		assertThrows(IllegalArgumentException.class, () -> new DelayEstimate(EstimateStatus.FEW_DATA, 1, null));
		assertThrows(IllegalArgumentException.class,
				() -> new DelayEstimate(EstimateStatus.NOT_ENOUGH_DATA, 1, min(1)));
		assertThrows(IllegalArgumentException.class, () -> new DelayEstimate(EstimateStatus.OK, -1, min(1)));
	}
}
