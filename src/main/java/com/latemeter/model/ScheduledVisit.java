package com.latemeter.model;

import java.util.Objects;

/**
 * Един курс по разписание минава през една спирка: часът на спирката заедно с
 * курса и линията му, за да може разписанието на спирка да покаже номер и посока
 * без отделна заявка за всеки курс.
 */
public record ScheduledVisit(Route route, Trip trip, StopTime stopTime) {

	public ScheduledVisit {
		Objects.requireNonNull(route, "route");
		Objects.requireNonNull(trip, "trip");
		Objects.requireNonNull(stopTime, "stopTime");
	}
}
