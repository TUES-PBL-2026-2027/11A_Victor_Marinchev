package com.latemeter.service;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

import com.latemeter.service.estimation.DelayEstimator;

/**
 * One number for a group of delays, or NOT_ENOUGH_DATA.
 *
 * @param observations how many delays the group had, also when there were too few
 * @param delay        null exactly when the status is NOT_ENOUGH_DATA
 */
public record DelayEstimate(EstimateStatus status, int observations, Duration delay) {

	public DelayEstimate {
		Objects.requireNonNull(status, "status");
		if (observations < 0) {
			throw new IllegalArgumentException("Observations cannot be negative, but was " + observations);
		}
		if ((status == EstimateStatus.NOT_ENOUGH_DATA) != (delay == null)) {
			throw new IllegalArgumentException("A delay must be given exactly when the status is not NOT_ENOUGH_DATA");
		}
	}

	/** The estimator is the Strategy: this class does not know how the number is computed. */
	static DelayEstimate of(List<Duration> delays, int minimumObservations, DelayEstimator estimator) {
		if (delays.size() < minimumObservations || delays.isEmpty()) {
			return new DelayEstimate(EstimateStatus.NOT_ENOUGH_DATA, delays.size(), null);
		}
		return new DelayEstimate(EstimateStatus.OK, delays.size(), estimator.estimate(delays));
	}

	/**
	 * A value from any number of delays but zero; below the minimum it is FEW_DATA, so that the
	 * page can show it as uncertain instead of hiding it.
	 */
	static DelayEstimate allowingFew(List<Duration> delays, int minimumObservations, DelayEstimator estimator) {
		if (delays.isEmpty()) {
			return new DelayEstimate(EstimateStatus.NOT_ENOUGH_DATA, 0, null);
		}
		EstimateStatus status = delays.size() < minimumObservations ? EstimateStatus.FEW_DATA : EstimateStatus.OK;
		return new DelayEstimate(status, delays.size(), estimator.estimate(delays));
	}
}
