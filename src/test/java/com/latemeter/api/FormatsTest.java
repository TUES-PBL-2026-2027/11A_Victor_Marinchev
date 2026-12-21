package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import com.latemeter.model.ServiceTime;

class FormatsTest {

	@Test
	void delayIsRoundedToTheNearestSecondHalfUp() {
		assertEquals(150L, Formats.seconds(Duration.ofSeconds(150)));
		assertEquals(-60L, Formats.seconds(Duration.ofSeconds(-60)));
		assertEquals(3L, Formats.seconds(Duration.ofMillis(2500)));
		assertEquals(2L, Formats.seconds(Duration.ofMillis(2499)));
		assertEquals(-2L, Formats.seconds(Duration.ofMillis(-2500)));
		assertEquals(-3L, Formats.seconds(Duration.ofMillis(-2501)));
		assertNull(Formats.seconds(null));
	}

	@Test
	void clockTimeIsHoursMinutesSecondsRoundedLikeTheDelay() {
		assertEquals("08:07:00", Formats.clock(LocalTime.of(8, 7)));
		assertEquals("08:07:03", Formats.clock(LocalTime.of(8, 7, 2, 500_000_000)));
		// 00:00:30 minus 2.5 s, rounded as -2.5 s is: to 00:00:28.
		assertEquals("00:00:28", Formats.clock(LocalTime.of(0, 0, 27, 500_000_000)));
		assertEquals("00:00:00", Formats.clock(LocalTime.of(23, 59, 59, 500_000_000)));
	}

	@Test
	void scheduledTimeAfterMidnightIsWrittenAsAClockTime() {
		assertEquals("08:05:00", Formats.clock(ServiceTime.parse("8:05:00")));
		assertEquals("01:10:00", Formats.clock(ServiceTime.parse("25:10:00")));
		assertEquals("00:00:00", Formats.clock(ServiceTime.parse("24:00:00")));
	}
}
