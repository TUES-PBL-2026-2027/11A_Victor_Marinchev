package com.latemeter.model;

import java.util.Objects;

/**
 * The key is (tripId, stopSequence), not (tripId, stopId), because a loop line
 * passes the same stop twice.
 */
public record StopTime(int tripId, int stopSequence, int stopId, ServiceTime scheduledArrival) {

	public StopTime {
		if (stopSequence < 0) {
			throw new IllegalArgumentException("Stop sequence must not be negative: " + stopSequence);
		}
		Objects.requireNonNull(scheduledArrival, "scheduledArrival");
	}
}
