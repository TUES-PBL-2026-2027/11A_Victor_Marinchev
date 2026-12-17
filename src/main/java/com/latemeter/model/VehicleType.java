package com.latemeter.model;

import java.util.Optional;

/** The names match the values in the routes.vehicle_type column. */
public enum VehicleType {
	BUS, TROLLEYBUS, TRAM, METRO;

	/**
	 * Only the standard route_type values from the GTFS specification for now; which
	 * ones the Sofia feed really uses is still to be checked.
	 *
	 * @return empty for a type the project does not track (e.g. rail), so that the
	 *         import can skip the line instead of stopping
	 */
	public static Optional<VehicleType> fromGtfsRouteType(int routeType) {
		return switch (routeType) {
			case 0 -> Optional.of(TRAM);
			case 1 -> Optional.of(METRO);
			case 3 -> Optional.of(BUS);
			case 11 -> Optional.of(TROLLEYBUS);
			default -> Optional.empty();
		};
	}
}
