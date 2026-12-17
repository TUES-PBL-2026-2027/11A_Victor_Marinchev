package com.latemeter.model;

import java.util.Optional;

/** The names match the values in the routes.vehicle_type column. */
public enum VehicleType {
	BUS, TROLLEYBUS, TRAM, METRO;

	/**
	 * These are the only route_type values in the Sofia feed (checked in December 2026).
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
