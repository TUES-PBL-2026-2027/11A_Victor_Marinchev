package com.latemeter.service;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;

/** @param byDayType for each day type, the hours 0–23 in order */
public record LineStatistics(LineKey line, Map<DayType, List<HourlyDelay>> byDayType) {

	public LineStatistics {
		Objects.requireNonNull(line, "line");
		// EnumMap keeps WEEKDAY before WEEKEND, unlike Map.copyOf.
		byDayType = Collections.unmodifiableMap(new EnumMap<>(byDayType));
	}

	public List<HourlyDelay> hours(DayType dayType) {
		return byDayType.get(dayType);
	}
}
