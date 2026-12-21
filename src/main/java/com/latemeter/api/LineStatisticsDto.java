package com.latemeter.api;

import java.time.LocalDate;
import java.util.List;

import com.latemeter.model.DayType;

/**
 * Use case 2. The period is the one used, also when it came from the defaults.
 *
 * @param dayTypes WEEKDAY and WEEKEND, each with all hours 0–23 in order
 */
public record LineStatisticsDto(LineDto line, LocalDate from, LocalDate to, List<DayTypeHours> dayTypes) {

	public record DayTypeHours(DayType dayType, List<HourlyDelayDto> hours) {
	}
}
