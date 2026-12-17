package com.latemeter.service.estimation;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The typical case. Unlike the average, the median is not shifted by a single
 * breakdown with a 40-minute delay.
 */
public final class MedianDelayEstimator implements DelayEstimator {

	@Override
	public Duration estimate(List<Duration> delays) {
		if (delays == null || delays.isEmpty()) {
			throw new IllegalArgumentException("No delays to compute a median from");
		}
		List<Duration> sorted = new ArrayList<>(delays);
		sorted.sort(null);
		int n = sorted.size();
		int middle = n / 2;
		if (n % 2 == 1) {
			return sorted.get(middle);
		}
		return sorted.get(middle - 1).plus(sorted.get(middle)).dividedBy(2);
	}
}
