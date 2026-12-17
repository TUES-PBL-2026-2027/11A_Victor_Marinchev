package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.List;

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

	@Test
	void majorityOfDatesDecidesTheTypeOfAService() {
		LocalDate friday = LocalDate.of(2026, 12, 25);
		LocalDate saturday = LocalDate.of(2026, 12, 26);
		LocalDate sunday = LocalDate.of(2026, 12, 27);

		assertEquals(DayType.WEEKEND, DayType.ofMajority(List.of(friday, saturday, sunday)));
		assertEquals(DayType.WEEKDAY, DayType.ofMajority(List.of(friday, saturday)));
		assertEquals(DayType.WEEKDAY, DayType.ofMajority(List.of(friday)));
	}

	@Test
	void serviceWithoutDatesHasNoType() {
		assertThrows(IllegalArgumentException.class, () -> DayType.ofMajority(List.of()));
	}
}
