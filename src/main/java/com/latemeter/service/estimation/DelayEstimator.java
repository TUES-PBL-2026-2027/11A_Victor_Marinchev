package com.latemeter.service.estimation;

import java.time.Duration;
import java.util.List;

/**
 * Правило, което свежда много закъснения до едно число (шаблонът Strategy).
 * Услугите зависят само от този интерфейс и не знаят как точно се смята оценката.
 */
public interface DelayEstimator {

	/**
	 * @param delays поне едно закъснение; отрицателните са ранни пристигания
	 * @throws IllegalArgumentException ако списъкът е празен
	 */
	Duration estimate(List<Duration> delays);
}
