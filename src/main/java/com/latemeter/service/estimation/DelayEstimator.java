package com.latemeter.service.estimation;

import java.time.Duration;
import java.util.List;

/**
 * The Strategy pattern: services depend only on this interface and do not know
 * how the estimate is computed.
 */
public interface DelayEstimator {

	/**
	 * @param delays at least one delay; negative ones are early arrivals
	 * @throws IllegalArgumentException if the list is empty
	 */
	Duration estimate(List<Duration> delays);
}
