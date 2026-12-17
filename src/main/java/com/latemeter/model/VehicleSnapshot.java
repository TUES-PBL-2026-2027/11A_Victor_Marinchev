package com.latemeter.model;

import java.time.Instant;
import java.util.Objects;

/**
 * No coordinates: only the trip and the stop the vehicle has reached are kept.
 *
 * @param tripId the trip's GTFS id (trips.gtfs_trip_id), not the internal key
 */
public record VehicleSnapshot(String tripId, int stopSequence, Instant timestamp) {

	public VehicleSnapshot {
		Objects.requireNonNull(tripId, "tripId");
		Objects.requireNonNull(timestamp, "timestamp");
	}
}
