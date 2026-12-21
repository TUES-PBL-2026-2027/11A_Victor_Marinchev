package com.latemeter.api;

import java.time.LocalDate;
import java.util.List;

import com.latemeter.model.DayType;

/**
 * Use case 3. The day type, mode and period are the ones used, also when they came from
 * the defaults.
 *
 * @param arrivals ordered by scheduled time; a night trip at 25:10 comes after 23:50
 */
public record TimetableDto(StopDto stop, DayType dayType, EstimateMode mode, LocalDate from, LocalDate to,
		List<TimetableRowDto> arrivals) {
}
