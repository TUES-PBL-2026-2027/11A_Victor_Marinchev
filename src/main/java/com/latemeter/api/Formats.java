package com.latemeter.api;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import com.latemeter.model.ServiceTime;

/**
 * Durations and times are written by us, not by Jackson: whole seconds and "HH:MM:SS" are
 * the agreed format whatever the Jackson settings are.
 */
final class Formats {

	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

	private static final long HALF_SECOND_NANOS = 500_000_000L;

	private Formats() {
	}

	/**
	 * Rounded to the nearest second, half up. The median of two delays can end in half a
	 * second; the expected time is rounded the same way, so the two always agree.
	 *
	 * @return null for a missing delay (NOT_ENOUGH_DATA)
	 */
	static Long seconds(Duration delay) {
		if (delay == null) {
			return null;
		}
		long seconds = delay.toSeconds();
		// toSeconds() rounds down, also for negative durations; the remainder is 0 to 1 s.
		return delay.toNanosPart() >= HALF_SECOND_NANOS ? seconds + 1 : seconds;
	}

	static String clock(LocalTime time) {
		return time.plusNanos(HALF_SECOND_NANOS).truncatedTo(ChronoUnit.SECONDS).format(CLOCK);
	}

	/** As a clock time: GTFS writes 01:10 after midnight as 25:10:00. */
	static String clock(ServiceTime time) {
		return clock(LocalTime.ofSecondOfDay(time.secondsOfDay() % (24 * 3600)));
	}
}
