package com.latemeter.api;

import com.latemeter.service.EstimateStatus;
import com.latemeter.service.NoDataReason;
import com.latemeter.service.RealisticArrival;

/**
 * One trip at the stop, estimated from its own arrivals only.
 *
 * @param scheduled    clock time "HH:MM:SS": the timetable's 25:10:00 is 01:10:00
 * @param expected     clock time; null exactly when the status is NOT_ENOUGH_DATA
 * @param status       OK from 3 days, FEW_DATA from 1 or 2 (a value, but uncertain), NOT_ENOUGH_DATA
 *                     without any
 * @param observations days with an arrival of the trip, one arrival per day
 * @param noData       with 0 days, why, if known: FIRST_STOP, LAST_STOP, STOP_NOT_MEASURED,
 *                     MEASURED_ELSEWHERE; otherwise null
 */
public record TimetableRowDto(LineDto line, String headsign, String scheduled, String expected,
		EstimateStatus status, int observations, Long delaySeconds, NoDataReason noData) {

	static TimetableRowDto of(RealisticArrival arrival) {
		return new TimetableRowDto(LineDto.of(arrival.line()), arrival.headsign(), Formats.clock(arrival.scheduled()),
				arrival.expected().map(Formats::clock).orElse(null), arrival.estimate().status(),
				arrival.estimate().observations(), Formats.seconds(arrival.estimate().delay()), arrival.noData());
	}
}
