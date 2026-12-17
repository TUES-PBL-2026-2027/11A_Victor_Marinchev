package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class DayTypeTest {

	@Test
	void mondayToFridayAreWeekdays() {
		assertEquals(DayType.WEEKDAY, DayType.of(LocalDate.of(2026, 12, 14))); // Monday
		assertEquals(DayType.WEEKDAY, DayType.of(LocalDate.of(2026, 12, 16))); // Wednesday
		assertEquals(DayType.WEEKDAY, DayType.of(LocalDate.of(2026, 12, 18))); // Friday
	}

	@Test
	void saturdayAndSundayAreWeekend() {
		assertEquals(DayType.WEEKEND, DayType.of(LocalDate.of(2026, 12, 19))); // Saturday
		assertEquals(DayType.WEEKEND, DayType.of(LocalDate.of(2026, 12, 20))); // Sunday
	}
}
