package com.latemeter.model;

import java.util.Objects;

/** @param id null until the line is stored in the database */
public record Route(Integer id, String gtfsRouteId, String shortName, VehicleType vehicleType) {

	public Route {
		Objects.requireNonNull(gtfsRouteId, "gtfsRouteId");
		Objects.requireNonNull(shortName, "shortName");
		Objects.requireNonNull(vehicleType, "vehicleType");
	}

	public LineKey lineKey() {
		return new LineKey(shortName, vehicleType);
	}
}
