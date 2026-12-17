package com.latemeter.service.estimation;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Типичният случай: медианата. За разлика от средното, една авария с 40 минути
 * закъснение не я измества.
 */
public final class MedianDelayEstimator implements DelayEstimator {

	@Override
	public Duration estimate(List<Duration> delays) {
		if (delays == null || delays.isEmpty()) {
			throw new IllegalArgumentException("Няма закъснения, от които да се изчисли медиана");
		}
		List<Duration> sorted = new ArrayList<>(delays);
		sorted.sort(null);
		int n = sorted.size();
		int middle = n / 2;
		if (n % 2 == 1) {
			return sorted.get(middle);
		}
		// Четен брой: средното на двата средни елемента.
		return sorted.get(middle - 1).plus(sorted.get(middle)).dividedBy(2);
	}
}
