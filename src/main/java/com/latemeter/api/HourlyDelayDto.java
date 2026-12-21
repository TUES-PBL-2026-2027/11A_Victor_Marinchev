package com.latemeter.api;

import com.latemeter.service.EstimateStatus;
import com.latemeter.service.HourlyDelay;

/** @param delaySeconds the median delay; null exactly when the status is NOT_ENOUGH_DATA */
public record HourlyDelayDto(int hour, EstimateStatus status, int observations, Long delaySeconds) {

	static HourlyDelayDto of(HourlyDelay hourly) {
		return new HourlyDelayDto(hourly.hour(), hourly.estimate().status(), hourly.estimate().observations(),
				Formats.seconds(hourly.estimate().delay()));
	}
}
