package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ServiceTimeTest {

	private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 12, 15);

	@Test
	void parsesOrdinaryTime() {
		ServiceTime time = ServiceTime.parse("08:11:00");

		assertEquals(8 * 3600 + 11 * 60, time.secondsOfDay());
		assertEquals("08:11:00", time.toString());
		assertEquals(ZonedDateTime.of(2026, 12, 15, 8, 11, 0, 0, ServiceTime.SOFIA).toInstant(),
				time.toInstant(SERVICE_DATE));
	}

	@Test
	void parsesSingleDigitHour() {
		assertEquals(ServiceTime.parse("08:11:00"), ServiceTime.parse("8:11:00"));
	}

	@Test
	void timeAfterMidnightFallsOnNextCalendarDay() {
		ServiceTime time = ServiceTime.parse("25:10:00");

		assertEquals(25 * 3600 + 10 * 60, time.secondsOfDay());
		assertEquals("25:10:00", time.toString());
		assertEquals(ZonedDateTime.of(2026, 12, 16, 1, 10, 0, 0, ServiceTime.SOFIA).toInstant(),
				time.toInstant(SERVICE_DATE));
	}

	@Test
	void countsFromNoonMinusTwelveHoursOnDaylightSavingDay() {
		// On 29 Mar 2026 the clock in Sofia jumps from 03:00 to 04:00.
		// 08:00 in the timetable must be 08:00 on the clock, not 09:00.
		LocalDate dstDay = LocalDate.of(2026, 3, 29);

		assertEquals(ZonedDateTime.of(2026, 3, 29, 8, 0, 0, 0, ServiceTime.SOFIA).toInstant(),
				ServiceTime.parse("08:00:00").toInstant(dstDay));
	}

	@ParameterizedTest
	@CsvSource({
			"08:00:00, 2026-12-15T08:10, 2026-12-15",
			"25:10:00, 2026-12-16T01:12, 2026-12-15",
			"24:05:00, 2026-12-15T23:58, 2026-12-15",
			"00:05:00, 2026-12-15T23:58, 2026-12-16",
			"47:50:00, 2026-12-17T00:05, 2026-12-15",
			"25:10:00, 2026-03-29T01:12, 2026-03-28" })
	void findsTheServiceDateClosestToAMoment(String scheduled, LocalDateTime moment, LocalDate expected) {
		assertEquals(expected, ServiceTime.parse(scheduled)
				.closestServiceDate(moment.atZone(ServiceTime.SOFIA).toInstant()));
	}

	@ParameterizedTest
	@CsvSource({
			"00:00:00, 0",
			"08:59:59, 8",
			"23:59:59, 23",
			"24:00:00, 0",
			"25:10:00, 1",
			"47:59:59, 23" })
	void clockHourWrapsTimesAfterMidnight(String scheduled, int expectedHour) {
		assertEquals(expectedHour, ServiceTime.parse(scheduled).clockHour());
	}

	@ParameterizedTest
	@CsvSource({
			"08:30:00, 08:30:00",
			"23:59:59, 23:59:59",
			"24:00:00, 00:00:00",
			"25:10:00, 01:10:00",
			"47:59:59, 23:59:59" })
	void clockTimeWrapsTimesAfterMidnight(String scheduled, String expected) {
		assertEquals(LocalTime.parse(expected), ServiceTime.parse(scheduled).clockTime());
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "abc", "08:11", "08:60:00", "08:11:60", "-1:00:00", "123:00:00", "08.11.00",
			"48:00:00" })
	void rejectsInvalidInput(String text) {
		assertThrows(IllegalArgumentException.class, () -> ServiceTime.parse(text));
	}

	@Test
	void rejectsSecondsOutsideRange() {
		assertThrows(IllegalArgumentException.class, () -> new ServiceTime(-1));
		assertThrows(IllegalArgumentException.class, () -> new ServiceTime(ServiceTime.MAX_SECONDS + 1));
	}
}
