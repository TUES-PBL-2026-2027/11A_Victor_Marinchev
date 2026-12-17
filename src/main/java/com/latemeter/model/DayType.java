package com.latemeter.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Тип ден, защото разписанието зависи от него.
 * Празник в делничен ден се брои за делник (ограничение, описано в E/R модела).
 */
public enum DayType {
	WEEKDAY, WEEKEND;

	public static DayType of(LocalDate date) {
		Objects.requireNonNull(date, "date");
		DayOfWeek day = date.getDayOfWeek();
		return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY ? WEEKEND : WEEKDAY;
	}
}
