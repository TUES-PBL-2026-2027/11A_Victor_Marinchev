package com.latemeter.data.repository;

import java.util.List;

import com.latemeter.model.Stop;

/** Спирките (таблица stops). */
public interface StopRepository {

	/**
	 * Записва спирката или обновява съществуващата със същия GTFS идентификатор.
	 * Ползва се от импорта на разписанието (стъпка 4).
	 *
	 * @return спирката с вътрешния ѝ ключ
	 */
	Stop upsert(Stop stop);

	/**
	 * Спирките с даден код, изписан на спирката. Списък, защото кодът не е
	 * уникален в схемата. Ползва се от реалистичното разписание (стъпка 7).
	 */
	List<Stop> findByCode(String code);
}
