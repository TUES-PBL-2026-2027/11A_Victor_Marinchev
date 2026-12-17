package com.latemeter.model;

import java.util.Objects;

/**
 * Спирка (таблица stops).
 *
 * @param id   вътрешният ключ; null, докато спирката не е записана в базата
 * @param code кодът, изписан на спирката; може да липсва
 */
public record Stop(Integer id, String gtfsStopId, String code, String name, double latitude, double longitude) {

	public Stop {
		Objects.requireNonNull(gtfsStopId, "gtfsStopId");
		Objects.requireNonNull(name, "name");
		if (latitude < -90 || latitude > 90) {
			throw new IllegalArgumentException("Географската ширина трябва да е между -90 и 90, а е " + latitude);
		}
		if (longitude < -180 || longitude > 180) {
			throw new IllegalArgumentException("Географската дължина трябва да е между -180 и 180, а е " + longitude);
		}
	}
}
