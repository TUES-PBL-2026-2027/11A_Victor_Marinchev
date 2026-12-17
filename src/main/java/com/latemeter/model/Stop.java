package com.latemeter.model;

import java.util.Objects;

/**
 * @param id   null until the stop is stored in the database
 * @param code the code shown at the stop; may be missing
 */
public record Stop(Integer id, String gtfsStopId, String code, String name, double latitude, double longitude) {

	public Stop {
		Objects.requireNonNull(gtfsStopId, "gtfsStopId");
		Objects.requireNonNull(name, "name");
		if (latitude < -90 || latitude > 90) {
			throw new IllegalArgumentException("Latitude must be between -90 and 90, but was " + latitude);
		}
		if (longitude < -180 || longitude > 180) {
			throw new IllegalArgumentException("Longitude must be between -180 and 180, but was " + longitude);
		}
	}
}
