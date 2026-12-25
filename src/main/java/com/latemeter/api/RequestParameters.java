package com.latemeter.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;

/**
 * Reads the query parameters, which arrive as text, so that every wrong value gives our own
 * error code and not Spring's. A blank value counts as missing, as an empty field of a form.
 */
final class RequestParameters {

	/** Four whole weeks: every day of the week the same number of times. */
	static final int DEFAULT_PERIOD_DAYS = 28;

	/** A leap year: a longer period is almost surely a mistake and a slow query. */
	static final int MAX_PERIOD_DAYS = 366;

	/** Strict: "8:30" or "08:30" would be read differently by different clients. */
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")
			.withResolverStyle(ResolverStyle.STRICT);

	private RequestParameters() {
	}

	/**
	 * Both ends inclusive. Without "to" the period ends today; without "from" it starts
	 * 27 days before its end.
	 */
	static DateRange period(String from, String to, LocalDate today) {
		LocalDate end = isMissing(to) ? today : date(to, "to");
		LocalDate start = isMissing(from) ? end.minusDays(DEFAULT_PERIOD_DAYS - 1) : date(from, "from");
		if (start.isAfter(end) || ChronoUnit.DAYS.between(start, end) + 1 > MAX_PERIOD_DAYS) {
			throw new ApiException(ErrorCode.INVALID_PERIOD);
		}
		return new DateRange(start, end);
	}

	/** @param today the day type of today's timetable, used without a value */
	static DayType dayType(String text, DayType today) {
		return isMissing(text) ? today : enumValue(DayType.class, text, "dayType");
	}

	static EstimateMode mode(String text) {
		return isMissing(text) ? EstimateMode.MEDIAN : enumValue(EstimateMode.class, text, "mode");
	}

	static String required(String text, String name) {
		if (isMissing(text)) {
			throw new ApiException(ErrorCode.INVALID_PARAMETER, name);
		}
		return text.strip();
	}

	/** A required clock time "HH:MM:SS", as the API writes it: 00:00:00 to 23:59:59. */
	static LocalTime clockTime(String text, String name) {
		try {
			return LocalTime.parse(required(text, name), CLOCK);
		}
		catch (DateTimeParseException e) {
			throw new ApiException(ErrorCode.INVALID_PARAMETER, name);
		}
	}

	private static LocalDate date(String text, String name) {
		try {
			return LocalDate.parse(text.strip());
		}
		catch (DateTimeParseException e) {
			throw new ApiException(ErrorCode.INVALID_PARAMETER, name);
		}
	}

	private static <E extends Enum<E>> E enumValue(Class<E> type, String text, String name) {
		try {
			return Enum.valueOf(type, text.strip().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			throw new ApiException(ErrorCode.INVALID_PARAMETER, name);
		}
	}

	private static boolean isMissing(String text) {
		return text == null || text.isBlank();
	}
}
