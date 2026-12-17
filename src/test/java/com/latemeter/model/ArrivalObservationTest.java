package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;

class ArrivalObservationTest {

	private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 12, 15);

	@Test
	void lateArrivalGivesPositiveDelay() {
		ArrivalObservation observation = observe("08:11:00", sofia(15, 8, 14, 30));

		assertEquals(Duration.ofMinutes(3).plusSeconds(30), observation.delay());
	}

	@Test
	void earlyArrivalGivesNegativeDelay() {
		ArrivalObservation observation = observe("08:11:00", sofia(15, 8, 9, 0));

		assertEquals(Duration.ofMinutes(-2), observation.delay());
	}

	@Test
	void tripAfterMidnightComparesWithNextCalendarDay() {
		// The trip belongs to 15 Dec and is scheduled at 25:10, i.e. 01:10 on 16 Dec.
		ArrivalObservation observation = observe("25:10:00", sofia(16, 1, 12, 0));

		assertEquals(Duration.ofMinutes(2), observation.delay());
	}

	private static ArrivalObservation observe(String scheduled, Instant actual) {
		return new ArrivalObservation(null, 1, 5, SERVICE_DATE, ServiceTime.parse(scheduled), actual);
	}

	private static Instant sofia(int dayOfMonth, int hour, int minute, int second) {
		return ZonedDateTime.of(2026, 12, dayOfMonth, hour, minute, second, 0, ServiceTime.SOFIA).toInstant();
	}
}
