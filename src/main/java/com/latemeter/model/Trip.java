package com.latemeter.model;

import java.util.Objects;

/**
 * @param id       null until the trip is stored in the database
 * @param routeId  the line's internal key, not its GTFS id
 * @param headsign the destination shown on the vehicle; may be missing
 * @param active   false if the trip is missing from the new timetable
 */
public record Trip(Integer id, String gtfsTripId, int routeId, DayType dayType, String headsign, boolean active) {

	public Trip {
		Objects.requireNonNull(gtfsTripId, "gtfsTripId");
		Objects.requireNonNull(dayType, "dayType");
	}
}
