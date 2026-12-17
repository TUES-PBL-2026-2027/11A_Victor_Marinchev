package com.latemeter.model;

import java.util.Objects;

/**
 * A line as the passenger sees it. The number alone is not enough, because tram 5
 * and trolleybus 5 are different lines.
 * The fields match latemeter.tracked-lines in application.yml.
 */
public record LineKey(String number, VehicleType type) {

	public LineKey {
		if (number == null || number.isBlank()) {
			throw new IllegalArgumentException("Line number is missing");
		}
		Objects.requireNonNull(type, "type");
		number = number.strip();
	}
}
