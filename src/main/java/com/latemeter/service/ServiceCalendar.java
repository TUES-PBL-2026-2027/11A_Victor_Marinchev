package com.latemeter.service;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import com.latemeter.model.DayType;

/**
 * Which day types run on which date, by the last successful import: the default day type of the
 * API. Kept in memory, because the schema has no service dates; every start imports again.
 */
public class ServiceCalendar {

	/** Replaced as a whole: the import writes it, the web requests read it. */
	private volatile Map<LocalDate, Set<DayType>> running = Map.of();

	/** @param dayTypesByDate the day types of the imported services on each of their dates */
	public void update(Map<LocalDate, Set<DayType>> dayTypesByDate) {
		running = Map.copyOf(dayTypesByDate);
	}

	/**
	 * WEEKEND when a weekend service of the tracked lines runs on the date, also on a holiday in the
	 * middle of the week such as 24 and 25 December; WEEKDAY when only weekday services do. Without
	 * any (before the first import, or a day of special timetables only) the day of the week decides.
	 */
	public DayType dayTypeOf(LocalDate date) {
		Set<DayType> dayTypes = running.getOrDefault(date, Set.of());
		if (dayTypes.contains(DayType.WEEKEND)) {
			return DayType.WEEKEND;
		}
		return dayTypes.isEmpty() ? DayType.of(date) : DayType.WEEKDAY;
	}
}
