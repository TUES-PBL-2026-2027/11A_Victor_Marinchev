package com.latemeter.data.repository;

import com.latemeter.model.Route;

/** Линиите (таблица routes). */
public interface RouteRepository {

	/**
	 * Записва линията или обновява съществуващата със същия GTFS идентификатор.
	 * Ползва се от импорта на разписанието (стъпка 4).
	 *
	 * @return линията с вътрешния ѝ ключ
	 */
	Route upsert(Route route);
}
