package com.latemeter.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Objects;

/**
 * The timetable depends on the day type. On a public holiday the weekend timetable
 * often runs, so the type of a trip comes from its service and not from the date.
 */
public enum DayType {
	WEEKDAY, WEEKEND;

	public static DayType of(LocalDate date) {
		Objects.requireNonNull(date, "date");
		DayOfWeek day = date.getDayOfWeek();
		return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY ? WEEKEND : WEEKDAY;
	}

	/**
	 * The type of a service that runs on these dates. The majority decides, because
	 * weekend services also run on public holidays in the middle of the week.
	 */
	public static DayType ofMajority(Collection<LocalDate> dates) {
		if (dates.isEmpty()) {
			throw new IllegalArgumentException("A service without dates has no day type");
		}
		long weekendDates = dates.stream().filter(date -> of(date) == WEEKEND).count();
		return weekendDates * 2 > dates.size() ? WEEKEND : WEEKDAY;
	}
}
