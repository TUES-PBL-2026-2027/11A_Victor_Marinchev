package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.latemeter.model.DayType;

class ServiceCalendarTest {

	private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 24);
	private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 26);

	private final ServiceCalendar calendar = new ServiceCalendar();

	@Test
	void beforeTheFirstImportTheDayOfTheWeekDecides() {
		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(THURSDAY));
		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(SATURDAY));
	}

	@Test
	void weekendServiceMakesAWeekdayDateAWeekend() {
		calendar.update(Map.of(THURSDAY, Set.of(DayType.WEEKEND)));

		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(THURSDAY));
	}

	@Test
	void weekendWinsWhenBothRun() {
		calendar.update(Map.of(THURSDAY, Set.of(DayType.WEEKDAY, DayType.WEEKEND)));

		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(THURSDAY));
	}

	@Test
	void onlyWeekdayServicesMakeAWeekday() {
		calendar.update(Map.of(SATURDAY, Set.of(DayType.WEEKDAY)));

		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(SATURDAY));
	}

	@Test
	void dateWithoutAnyServiceFallsBackToTheDayOfTheWeek() {
		calendar.update(Map.of(THURSDAY, Set.of(DayType.WEEKEND)));

		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(SATURDAY));
		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(THURSDAY.minusDays(1)));
	}

	@Test
	void newImportReplacesTheOldDates() {
		calendar.update(Map.of(THURSDAY, Set.of(DayType.WEEKEND)));
		calendar.update(Map.of(SATURDAY, Set.of(DayType.WEEKEND)));

		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(THURSDAY));
	}
}
