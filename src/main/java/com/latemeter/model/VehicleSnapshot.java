package com.latemeter.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Where a vehicle was heading at one moment. All ids are GTFS ids, not internal keys.
 *
 * @param stopId    the next stop; it changes when the vehicle reaches that stop
 * @param startDate the trip's day in the timetable; null if the feed does not send it
 * @param timestamp when the vehicle reported its position, not when it was downloaded
 */
public record VehicleSnapshot(String tripId, String routeId, String stopId, LocalDate startDate, Instant timestamp) {

	public VehicleSnapshot {
		Objects.requireNonNull(tripId, "tripId");
		Objects.requireNonNull(routeId, "routeId");
		Objects.requireNonNull(stopId, "stopId");
		Objects.requireNonNull(timestamp, "timestamp");
	}
}
