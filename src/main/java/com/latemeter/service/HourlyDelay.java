package com.latemeter.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.stream.IntStream;

/**
 * @param hour     the scheduled hour on the clock, 0–23
 * @param coverage how many trip runs and days the observations of the hour come from
 */
public record HourlyDelay(int hour, DelayEstimate estimate, Coverage coverage) {

	/** Every series has all of them, so that a chart has the whole 0–23 axis. */
	public static final int HOURS_PER_DAY = 24;

	public HourlyDelay {
		if (hour < 0 || hour >= HOURS_PER_DAY) {
			throw new IllegalArgumentException("Hour must be between 0 and 23, but was " + hour);
		}
		Objects.requireNonNull(estimate, "estimate");
		Objects.requireNonNull(coverage, "coverage");
	}

	/**
	 * @param byHour what was measured, by scheduled hour; a missing hour is an empty list
	 * @param hourly the value of one hour from what was measured in it
	 * @return hours 0–23 in order
	 */
	static <T> List<HourlyDelay> allHours(Map<Integer, List<T>> byHour,
			BiFunction<Integer, List<T>, HourlyDelay> hourly) {
		return IntStream.range(0, HOURS_PER_DAY)
				.mapToObj(hour -> hourly.apply(hour, byHour.getOrDefault(hour, List.of())))
				.toList();
	}
}
