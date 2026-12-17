package com.latemeter.data.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.latemeter.model.DayType;
import com.latemeter.model.ScheduledVisit;
import com.latemeter.model.StopTime;

/** Часовете на спирки (таблица stop_times). */
public interface StopTimeRepository {

	/**
	 * Записва часовете наведнъж; съществуващ час за същия курс и пореден номер
	 * се обновява. Ползва се от импорта на разписанието (стъпка 4).
	 */
	void upsertAll(Collection<StopTime> stopTimes);

	/**
	 * Часът по разписание, който измерва едно пристигане.
	 * Ползва се от събирането на закъснения (стъпка 5).
	 */
	Optional<StopTime> find(int tripId, int stopSequence);

	/**
	 * Разписанието на спирка: активните курсове за даден тип ден, подредени по час.
	 * Ползва се от реалистичното разписание (стъпка 7).
	 */
	List<ScheduledVisit> findActiveByStop(int stopId, DayType dayType);
}
