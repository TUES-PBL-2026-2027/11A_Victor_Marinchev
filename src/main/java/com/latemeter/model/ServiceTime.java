package com.latemeter.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Час от разписанието като секунди от полунощ на деня на курса.
 * Може да е след 24:00: GTFS записва курс в 01:10 след полунощ като 25:10:00,
 * за да остане в деня, в който курсът е тръгнал.
 */
public record ServiceTime(int secondsOfDay) implements Comparable<ServiceTime> {

	/**
	 * Часовете в GTFS на ЦГМ са местно софийско време. Единственото място, където
	 * е записана зоната: ползват я и delay(), и main(), който я прави зона по
	 * подразбиране на JVM.
	 */
	public static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");

	/** 47:59:59, същата граница като CHECK в stop_times.scheduled_arrival_sec. */
	public static final int MAX_SECONDS = 48 * 3600 - 1;

	private static final Pattern FORMAT = Pattern.compile("(\\d{1,2}):([0-5]\\d):([0-5]\\d)");

	public ServiceTime {
		if (secondsOfDay < 0 || secondsOfDay > MAX_SECONDS) {
			throw new IllegalArgumentException(
					"Часът по разписание трябва да е между 0 и " + MAX_SECONDS
							+ " секунди (00:00:00–47:59:59), а е " + secondsOfDay);
		}
	}

	/** Разбира формата от GTFS: „08:11:00“, „8:11:00“ или „25:10:00“. */
	public static ServiceTime parse(String text) {
		if (text == null) {
			throw new IllegalArgumentException("Липсва час по разписание");
		}
		Matcher m = FORMAT.matcher(text.strip());
		if (!m.matches()) {
			throw new IllegalArgumentException(
					"Невалиден час по разписание: \"" + text + "\" (очаква се ЧЧ:ММ:СС, напр. 08:11:00 или 25:10:00)");
		}
		int hours = Integer.parseInt(m.group(1));
		int minutes = Integer.parseInt(m.group(2));
		int seconds = Integer.parseInt(m.group(3));
		return new ServiceTime(hours * 3600 + minutes * 60 + seconds);
	}

	/**
	 * Реалният момент на този час за курс от дадена дата.
	 * GTFS брои часа от „обед минус 12 часа“, а не от полунощ. Двете съвпадат
	 * освен в дните на смяна на лятното часово време, когато полунощ е на час
	 * разстояние от „обед минус 12 часа“.
	 */
	public Instant toInstant(LocalDate serviceDate, ZoneId zone) {
		Objects.requireNonNull(serviceDate, "serviceDate");
		Objects.requireNonNull(zone, "zone");
		return serviceDate.atTime(LocalTime.NOON).atZone(zone)
				.minusHours(12)
				.plusSeconds(secondsOfDay)
				.toInstant();
	}

	/** Същото като {@link #toInstant(LocalDate, ZoneId)} за София. */
	public Instant toInstant(LocalDate serviceDate) {
		return toInstant(serviceDate, SOFIA);
	}

	@Override
	public int compareTo(ServiceTime other) {
		return Integer.compare(secondsOfDay, other.secondsOfDay);
	}

	/** Във формата на GTFS, напр. „25:10:00“. */
	@Override
	public String toString() {
		return String.format("%02d:%02d:%02d", secondsOfDay / 3600, secondsOfDay / 60 % 60, secondsOfDay % 60);
	}
}
