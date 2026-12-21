package com.latemeter.service;

import java.util.List;
import java.util.Objects;

import com.latemeter.model.ArrivalObservation;

/**
 * One trip at a stop, day by day: its line, scheduled clock time and day type.
 *
 * @param days     one arrival per service date, the first one, ordered by date
 * @param estimate of these days only; there is no fallback to the hour here
 */
public record TripHistory(List<ArrivalObservation> days, DelayEstimate estimate) {

	public TripHistory {
		days = List.copyOf(days);
		Objects.requireNonNull(estimate, "estimate");
	}
}
