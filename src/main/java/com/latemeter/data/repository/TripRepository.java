package com.latemeter.data.repository;

import java.util.Optional;
import java.util.Set;

import com.latemeter.model.Trip;

/** Курсовете (таблица trips). Курсовете не се трият, а стават неактивни. */
public interface TripRepository {

	/**
	 * Записва курса или обновява съществуващия със същия GTFS идентификатор,
	 * включително active. Ползва се от импорта на разписанието (стъпка 4).
	 *
	 * @return курсът с вътрешния му ключ
	 */
	Trip upsert(Trip trip);

	/**
	 * Прави неактивни всички активни курсове, чийто GTFS идентификатор липсва
	 * в новото разписание. Ползва се от импорта (стъпка 4).
	 *
	 * @return колко курса са станали неактивни
	 */
	int deactivateAllExcept(Set<String> gtfsTripIds);

	/**
	 * Курсът по идентификатора, който идва в данните в реално време.
	 * Ползва се от събирането на закъснения (стъпка 5).
	 */
	Optional<Trip> findByGtfsTripId(String gtfsTripId);
}
