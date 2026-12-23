package com.latemeter.service;

import java.time.LocalTime;
import java.util.Objects;
import java.util.Optional;

import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;

/**
 * One trip in the realistic timetable of a stop.
 *
 * @param headsign may be missing, as in the timetable
 * @param estimate of the trip itself only: OK from 3 days, FEW_DATA from 1 or 2, NOT_ENOUGH_DATA
 *                 without any
 * @param noData   why there is no day at all, if known; null whenever there is a day
 */
public record RealisticArrival(LineKey line, String headsign, ServiceTime scheduled, DelayEstimate estimate,
		NoDataReason noData) {

	public RealisticArrival {
		Objects.requireNonNull(line, "line");
		Objects.requireNonNull(scheduled, "scheduled");
		Objects.requireNonNull(estimate, "estimate");
		if (noData != null && estimate.observations() > 0) {
			throw new IllegalArgumentException("A trip with arrivals has no reason for missing them");
		}
	}

	public RealisticArrival(LineKey line, String headsign, ServiceTime scheduled, DelayEstimate estimate) {
		this(line, headsign, scheduled, estimate, null);
	}

	/**
	 * The time on the clock, empty with NOT_ENOUGH_DATA. It wraps around midnight: 25:10
	 * with a 3-minute delay is 01:13, and 00:01 one minute early is 00:00.
	 */
	public Optional<LocalTime> expected() {
		if (estimate.delay() == null) {
			return Optional.empty();
		}
		return Optional.of(scheduled.clockTime().plus(estimate.delay()));
	}
}
