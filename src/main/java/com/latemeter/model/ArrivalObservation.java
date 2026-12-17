package com.latemeter.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * The delay is not stored; delay() computes it.
 *
 * @param id               null until the observation is stored
 * @param serviceDate      the trip's day in the timetable; a trip at 25:10 belongs
 *                         to the previous day
 * @param scheduledArrival not a column in arrival_observations; it comes from
 *                         stop_times by (tripId, stopSequence)
 */
public record ArrivalObservation(Long id, int tripId, int stopSequence, LocalDate serviceDate,
		ServiceTime scheduledArrival, Instant actualArrival) {

	public ArrivalObservation {
		Objects.requireNonNull(serviceDate, "serviceDate");
		Objects.requireNonNull(scheduledArrival, "scheduledArrival");
		Objects.requireNonNull(actualArrival, "actualArrival");
	}

	/** Negative for an early arrival. */
	public Duration delay() {
		return Duration.between(scheduledArrival.toInstant(serviceDate), actualArrival);
	}
}
