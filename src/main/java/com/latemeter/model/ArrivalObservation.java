package com.latemeter.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Реално пристигане на курс на спирка в даден ден (таблица arrival_observations).
 * Закъснението не се пази, а се изчислява от delay().
 *
 * @param id               вътрешният ключ; null, докато наблюдението не е записано
 * @param serviceDate      денят на курса по разписание; курс в 25:10 е от предния ден
 * @param scheduledArrival часът по разписание; не е колона в таблицата, а идва от
 *                         stop_times по (tripId, stopSequence)
 * @param actualArrival    реалният момент на пристигане
 */
public record ArrivalObservation(Long id, int tripId, int stopSequence, LocalDate serviceDate,
		ServiceTime scheduledArrival, Instant actualArrival) {

	public ArrivalObservation {
		Objects.requireNonNull(serviceDate, "serviceDate");
		Objects.requireNonNull(scheduledArrival, "scheduledArrival");
		Objects.requireNonNull(actualArrival, "actualArrival");
	}

	/** Реалният момент минус часа по разписание; отрицателно при ранно пристигане. */
	public Duration delay() {
		return Duration.between(scheduledArrival.toInstant(serviceDate), actualArrival);
	}
}
