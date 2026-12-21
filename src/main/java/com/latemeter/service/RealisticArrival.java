package com.latemeter.service;

import java.time.LocalTime;
import java.util.Objects;
import java.util.Optional;

import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;

/**
 * One trip in the realistic timetable of a stop.
 *
 * @param headsign  may be missing, as in the timetable
 * @param estimate  of its line, stop, scheduled hour and day type
 */
public record RealisticArrival(LineKey line, String headsign, ServiceTime scheduled, DelayEstimate estimate) {

	public RealisticArrival {
		Objects.requireNonNull(line, "line");
		Objects.requireNonNull(scheduled, "scheduled");
		Objects.requireNonNull(estimate, "estimate");
	}

	/**
	 * The time on the clock, empty with NOT_ENOUGH_DATA. It wraps around midnight: 25:10
	 * with a 3-minute delay is 01:13, and 00:01 one minute early is 00:00.
	 */
	public Optional<LocalTime> expected() {
		if (estimate.delay() == null) {
			return Optional.empty();
		}
		return Optional.of(LocalTime.MIDNIGHT.plusSeconds(scheduled.secondsOfDay()).plus(estimate.delay()));
	}
}
