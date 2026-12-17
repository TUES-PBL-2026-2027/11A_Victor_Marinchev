package com.latemeter.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;

/**
 * The timetable depends on the day type. A public holiday on a weekday counts as
 * a weekday (a limitation described in the E/R model).
 */
public enum DayType {
	WEEKDAY, WEEKEND;

	public static DayType of(LocalDate date) {
		Objects.requireNonNull(date, "date");
		DayOfWeek day = date.getDayOfWeek();
		return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY ? WEEKEND : WEEKDAY;
	}
}
