package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class DateRangeTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 19);

	@Test
	void oneDayIsAValidPeriod() {
		assertDoesNotThrow(() -> new DateRange(DAY, DAY));
	}

	@Test
	void startAfterEndIsRejected() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> new DateRange(DAY, DAY.minusDays(1)));
		assertEquals("Period start 2026-12-19 is after its end 2026-12-18", e.getMessage());
	}

	@Test
	void bothEndsAreRequired() {
		assertThrows(NullPointerException.class, () -> new DateRange(null, DAY));
		assertThrows(NullPointerException.class, () -> new DateRange(DAY, null));
	}
}
