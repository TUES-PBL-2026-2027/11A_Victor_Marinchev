package com.latemeter.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A timetable time as seconds since midnight of the service day.
 * It can be past 24:00: GTFS writes a trip at 01:10 after midnight as 25:10:00,
 * so that it stays in the day on which the trip started.
 */
public record ServiceTime(int secondsOfDay) implements Comparable<ServiceTime> {

	/**
	 * The times in the Sofia GTFS are local Sofia time. This is the only place that
	 * defines the zone: delay() uses it, and so does main(), which makes it the
	 * JVM's default zone.
	 */
	public static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");

	private static final int SECONDS_PER_MINUTE = 60;
	private static final int SECONDS_PER_HOUR = 60 * SECONDS_PER_MINUTE;
	private static final int HOURS_PER_DAY = 24;
	private static final int SECONDS_PER_DAY = HOURS_PER_DAY * SECONDS_PER_HOUR;

	/** 47:59:59, the same limit as the CHECK on stop_times.scheduled_arrival_sec. */
	public static final int MAX_SECONDS = 2 * SECONDS_PER_DAY - 1;

	private static final Pattern FORMAT = Pattern.compile("(\\d{1,2}):([0-5]\\d):([0-5]\\d)");

	public ServiceTime {
		if (secondsOfDay < 0 || secondsOfDay > MAX_SECONDS) {
			throw new IllegalArgumentException(
					"Scheduled time must be between 0 and " + MAX_SECONDS
							+ " seconds (00:00:00–47:59:59), but was " + secondsOfDay);
		}
	}

	/** Accepts the GTFS formats: "08:11:00", "8:11:00" or "25:10:00". */
	public static ServiceTime parse(String text) {
		if (text == null) {
			throw new IllegalArgumentException("Scheduled time is missing");
		}
		Matcher m = FORMAT.matcher(text.strip());
		if (!m.matches()) {
			throw new IllegalArgumentException(
					"Invalid scheduled time: \"" + text + "\" (expected HH:MM:SS, e.g. 08:11:00 or 25:10:00)");
		}
		int hours = Integer.parseInt(m.group(1));
		int minutes = Integer.parseInt(m.group(2));
		int seconds = Integer.parseInt(m.group(3));
		return new ServiceTime(hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE + seconds);
	}

	/**
	 * GTFS counts the time from "noon minus 12 hours", not from midnight. The two are
	 * the same except on the days when the clock changes, when midnight is an hour
	 * away from "noon minus 12 hours".
	 */
	public Instant toInstant(LocalDate serviceDate) {
		Objects.requireNonNull(serviceDate, "serviceDate");
		return serviceDate.atTime(LocalTime.NOON).atZone(SOFIA)
				.minusHours(12)
				.plusSeconds(secondsOfDay)
				.toInstant();
	}

	/**
	 * The service date on which this scheduled time is closest to the given moment.
	 * 25:10 seen at 01:12 belongs to the previous day, and 00:05 seen at 23:58 to the next.
	 */
	public LocalDate closestServiceDate(Instant moment) {
		LocalDate day = moment.atZone(SOFIA).toLocalDate();
		// Two days back, because a scheduled time can be almost 48 hours after midnight.
		return Stream.of(day.minusDays(2), day.minusDays(1), day, day.plusDays(1))
				.min(Comparator.comparing(date -> Duration.between(toInstant(date), moment).abs()))
				.orElseThrow();
	}

	/**
	 * The hour on the clock, 0–23: 25:10 is in hour 1. The trip stays in its own
	 * service day, so its day type does not change.
	 */
	public int clockHour() {
		return secondsOfDay / SECONDS_PER_HOUR % HOURS_PER_DAY;
	}

	/** The time on the clock, as the passenger reads it: 25:10 is 01:10. */
	public LocalTime clockTime() {
		return LocalTime.ofSecondOfDay(secondsOfDay % SECONDS_PER_DAY);
	}

	@Override
	public int compareTo(ServiceTime other) {
		return Integer.compare(secondsOfDay, other.secondsOfDay);
	}

	/** In the GTFS format, e.g. "25:10:00". */
	@Override
	public String toString() {
		return String.format("%02d:%02d:%02d", secondsOfDay / SECONDS_PER_HOUR,
				secondsOfDay / SECONDS_PER_MINUTE % SECONDS_PER_MINUTE, secondsOfDay % SECONDS_PER_MINUTE);
	}
}
