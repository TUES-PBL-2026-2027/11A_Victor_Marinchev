package com.latemeter.service.estimation;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * A cautious estimate using the nearest-rank method. For p = 90 the result is a
 * delay that is not exceeded in at least 9 out of 10 cases, and it is always one
 * of the delays actually observed.
 */
public final class PercentileDelayEstimator implements DelayEstimator {

	private final double percentile;

	/** @param percentile from 0 to 100 inclusive, e.g. 90 */
	public PercentileDelayEstimator(double percentile) {
		if (Double.isNaN(percentile) || percentile < 0 || percentile > 100) {
			throw new IllegalArgumentException("Percentile must be between 0 and 100, but was " + percentile);
		}
		this.percentile = percentile;
	}

	public double percentile() {
		return percentile;
	}

	@Override
	public Duration estimate(List<Duration> delays) {
		if (delays == null || delays.isEmpty()) {
			throw new IllegalArgumentException(
					"No delays to compute percentile " + percentile + " from");
		}
		List<Duration> sorted = new ArrayList<>(delays);
		sorted.sort(null);
		int n = sorted.size();
		// The rank goes from 1 to n; for p = 0 the smallest delay is used.
		int rank = (int) Math.ceil(percentile * n / 100.0);
		return sorted.get(Math.max(rank, 1) - 1);
	}
}
