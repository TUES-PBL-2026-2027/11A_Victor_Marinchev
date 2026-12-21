package com.latemeter.api;

import com.latemeter.service.EstimateStatus;
import com.latemeter.service.RealisticArrival;

/**
 * One trip at the stop.
 *
 * @param scheduled    clock time "HH:MM:SS": the timetable's 25:10:00 is 01:10:00
 * @param expected     clock time; null exactly when the status is NOT_ENOUGH_DATA
 * @param observations of the trip's group: line, stop, scheduled hour and day type
 */
public record TimetableRowDto(LineDto line, String headsign, String scheduled, String expected,
		EstimateStatus status, int observations, Long delaySeconds) {

	static TimetableRowDto of(RealisticArrival arrival) {
		return new TimetableRowDto(LineDto.of(arrival.line()), arrival.headsign(), Formats.clock(arrival.scheduled()),
				arrival.expected().map(Formats::clock).orElse(null), arrival.estimate().status(),
				arrival.estimate().observations(), Formats.seconds(arrival.estimate().delay()));
	}
}
