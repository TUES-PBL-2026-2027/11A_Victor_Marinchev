package com.latemeter.model;

import java.util.Objects;

/**
 * Линия, както я вижда пътникът: номер и вид превозно средство.
 * Само номерът не стига, защото трамвай 5 и тролейбус 5 са различни линии.
 * Полетата съвпадат с latemeter.tracked-lines в application.yml.
 */
public record LineKey(String number, VehicleType type) {

	public LineKey {
		if (number == null || number.isBlank()) {
			throw new IllegalArgumentException("Липсва номер на линия");
		}
		Objects.requireNonNull(type, "type");
		number = number.strip();
	}
}
