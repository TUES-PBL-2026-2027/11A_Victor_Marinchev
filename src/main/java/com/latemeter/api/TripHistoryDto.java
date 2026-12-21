package com.latemeter.api;

import java.time.LocalDate;
import java.util.List;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DayType;
import com.latemeter.model.ServiceTime;
import com.latemeter.service.EstimateStatus;

/**
 * One trip at a stop, day by day. The day type, mode and period are the ones used, also when
 * they came from the defaults.
 *
 * @param scheduled    clock time "HH:MM:SS", as in the timetable rows
 * @param status       as in the trip's row: OK from 3 days, FEW_DATA from 1 or 2, NOT_ENOUGH_DATA without any
 * @param observations days with an arrival
 * @param delaySeconds of the trip by the mode; null exactly when the status is NOT_ENOUGH_DATA
 * @param days         ordered by date
 */
public record TripHistoryDto(StopDto stop, LineDto line, String scheduled, DayType dayType, EstimateMode mode,
		LocalDate from, LocalDate to, EstimateStatus status, int observations, Long delaySeconds, List<Day> days) {

	/**
	 * @param date         the service date: a trip at 01:10 after midnight keeps the date it started on
	 * @param arrival      clock time of the arrival
	 * @param delaySeconds negative for an early arrival
	 */
	public record Day(LocalDate date, String arrival, long delaySeconds) {

		static Day of(ArrivalObservation observation) {
			return new Day(observation.serviceDate(),
					Formats.clock(observation.actualArrival().atZone(ServiceTime.SOFIA).toLocalTime()),
					Formats.seconds(observation.delay()));
		}
	}
}
