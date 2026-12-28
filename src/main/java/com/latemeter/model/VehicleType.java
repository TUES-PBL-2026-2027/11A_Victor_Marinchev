package com.latemeter.model;

import java.util.Optional;

/** The names match the values in the routes.vehicle_type column. */
public enum VehicleType {
	BUS, TROLLEYBUS, TRAM, METRO;

	// The route_type values of the GTFS Schedule reference.
	private static final int GTFS_TRAM = 0;
	private static final int GTFS_SUBWAY = 1;
	private static final int GTFS_BUS = 3;
	private static final int GTFS_TROLLEYBUS = 11;

	/**
	 * These are the only route_type values in the Sofia feed (checked in December 2026).
	 *
	 * @return empty for a type the project does not track (e.g. rail), so that the
	 *         import can skip the line instead of stopping
	 */
	public static Optional<VehicleType> fromGtfsRouteType(int routeType) {
		return switch (routeType) {
			case GTFS_TRAM -> Optional.of(TRAM);
			case GTFS_SUBWAY -> Optional.of(METRO);
			case GTFS_BUS -> Optional.of(BUS);
			case GTFS_TROLLEYBUS -> Optional.of(TROLLEYBUS);
			default -> Optional.empty();
		};
	}
}
