package com.latemeter.api;

import com.latemeter.model.LineKey;
import com.latemeter.model.VehicleType;

/** A line as in application.yml, e.g. {"number":"20","type":"TRAM"}. */
public record LineDto(String number, VehicleType type) {

	static LineDto of(LineKey line) {
		return new LineDto(line.number(), line.type());
	}
}
