package com.latemeter.model;

import java.util.Objects;

/**
 * One scheduled stop of a trip, together with the trip and its line, so that a
 * stop's timetable can show number and direction without a query per trip.
 */
public record ScheduledVisit(Route route, Trip trip, StopTime stopTime) {

	public ScheduledVisit {
		Objects.requireNonNull(route, "route");
		Objects.requireNonNull(trip, "trip");
		Objects.requireNonNull(stopTime, "stopTime");
	}
}
