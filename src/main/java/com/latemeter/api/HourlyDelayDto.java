package com.latemeter.api;

import com.latemeter.service.EstimateStatus;
import com.latemeter.service.HourlyDelay;

/**
 * @param observations what the minimum of 3 counts: arrivals, or added delays on the heat map
 * @param trips        trip runs (one trip on one service date) the observations come from
 * @param days         service dates the observations come from
 * @param delaySeconds the median delay; null exactly when the status is NOT_ENOUGH_DATA
 */
public record HourlyDelayDto(int hour, EstimateStatus status, int observations, int trips, int days,
		Long delaySeconds) {

	static HourlyDelayDto of(HourlyDelay hourly) {
		return new HourlyDelayDto(hourly.hour(), hourly.estimate().status(), hourly.estimate().observations(),
				hourly.coverage().trips(), hourly.coverage().days(), Formats.seconds(hourly.estimate().delay()));
	}
}
