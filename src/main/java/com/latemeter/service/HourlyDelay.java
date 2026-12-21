package com.latemeter.service;

import java.util.Objects;

/** @param hour the scheduled hour on the clock, 0–23 */
public record HourlyDelay(int hour, DelayEstimate estimate) {

	public HourlyDelay {
		if (hour < 0 || hour > 23) {
			throw new IllegalArgumentException("Hour must be between 0 and 23, but was " + hour);
		}
		Objects.requireNonNull(estimate, "estimate");
	}
}
