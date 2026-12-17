package com.latemeter.data.repository;

import java.time.LocalDate;
import java.util.List;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.LineKey;

/**
 * Наблюденията на пристигания (таблица arrival_observations).
 *
 * Хранилището не смята закъснение. Върнатите наблюдения носят часа по разписание
 * от stop_times, а закъснението идва само от {@link ArrivalObservation#delay()},
 * за да се смята навсякъде по едно и също правило на GTFS.
 */
public interface ArrivalObservationRepository {

	/**
	 * Записва наблюдението. Ако за същия курс, пореден номер и ден вече има
	 * наблюдение, новото се пропуска. Полето scheduledArrival не се записва:
	 * то винаги се чете от stop_times. Ползва се от събирането (стъпка 5).
	 *
	 * @return true, ако е записан нов ред; false при дубликат
	 */
	boolean save(ArrivalObservation observation);

	/**
	 * Наблюденията на линия за дните от from до to включително, и на неактивни
	 * курсове. Ползва се от статистиката за линия (стъпка 6) и от класацията (стъпка 8).
	 */
	List<ArrivalObservation> findByLine(LineKey line, LocalDate from, LocalDate to);

	/**
	 * Наблюденията на спирка за дните от from до to включително.
	 * Ползва се от реалистичното разписание (стъпка 7).
	 */
	List<ArrivalObservation> findByStop(int stopId, LocalDate from, LocalDate to);
}
