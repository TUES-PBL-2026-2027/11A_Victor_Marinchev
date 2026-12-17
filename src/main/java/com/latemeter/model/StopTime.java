package com.latemeter.model;

import java.util.Objects;

/**
 * Кога курсът трябва да е на дадена спирка (таблица stop_times).
 * Ключът е (tripId, stopSequence), а не (tripId, stopId), защото кръгова линия
 * минава два пъти през една и съща спирка.
 */
public record StopTime(int tripId, int stopSequence, int stopId, ServiceTime scheduledArrival) {

	public StopTime {
		if (stopSequence < 0) {
			throw new IllegalArgumentException("Поредният номер на спирката не може да е отрицателен: " + stopSequence);
		}
		Objects.requireNonNull(scheduledArrival, "scheduledArrival");
	}
}
