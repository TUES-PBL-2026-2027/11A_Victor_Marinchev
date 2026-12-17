package com.latemeter.model;

import java.util.Objects;

/**
 * Линия на градския транспорт (таблица routes).
 *
 * @param id вътрешният ключ; null, докато линията не е записана в базата
 */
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
