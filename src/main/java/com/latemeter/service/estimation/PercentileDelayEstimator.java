package com.latemeter.service.estimation;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Предпазлива оценка: p-тият перцентил по метода „най-близък ранг“.
 * При p = 90 резултатът е закъснение, което не е надвишено в поне 9 от 10 случая,
 * и винаги е едно от реално наблюдаваните закъснения.
 */
public final class PercentileDelayEstimator implements DelayEstimator {

	private final double percentile;

	/** @param percentile от 0 до 100 включително, напр. 90 */
	public PercentileDelayEstimator(double percentile) {
		if (Double.isNaN(percentile) || percentile < 0 || percentile > 100) {
			throw new IllegalArgumentException("Перцентилът трябва да е между 0 и 100, а е " + percentile);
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
					"Няма закъснения, от които да се изчисли " + percentile + "-ият перцентил");
		}
		List<Duration> sorted = new ArrayList<>(delays);
		sorted.sort(null);
		int n = sorted.size();
		// Рангът е от 1 до n; при p = 0 се взема най-малкото закъснение.
		int rank = (int) Math.ceil(percentile * n / 100.0);
		return sorted.get(Math.max(rank, 1) - 1);
	}
}
