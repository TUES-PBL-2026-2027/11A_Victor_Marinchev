package com.latemeter.model;

import java.util.Optional;

/** Вид превозно средство. Името съвпада със стойностите в колоната routes.vehicle_type. */
public enum VehicleType {
	BUS, TROLLEYBUS, TRAM, METRO;

	/**
	 * Превежда route_type от GTFS (routes.txt) към вид превозно средство.
	 * Засега само стандартните стойности от спецификацията; какво реално ползва ЦГМ
	 * ще проверим при импорта.
	 *
	 * @return празно за вид, който проектът не следи (напр. влак), за да може
	 *         импортът да пропусне линията, вместо да спре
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
