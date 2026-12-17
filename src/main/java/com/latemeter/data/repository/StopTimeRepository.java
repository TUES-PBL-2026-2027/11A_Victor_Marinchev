package com.latemeter.data.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.latemeter.model.DayType;
import com.latemeter.model.ScheduledVisit;
import com.latemeter.model.StopTime;

public interface StopTimeRepository {

	/** An existing time for the same trip and stop sequence is updated. */
	void upsertAll(Collection<StopTime> stopTimes);

	Optional<StopTime> find(int tripId, int stopSequence);

	/** Ordered by trip and stop sequence. */
	List<StopTime> findByTrips(Set<Integer> tripIds);

	/** Only active trips of the given day type, ordered by time. */
	List<ScheduledVisit> findActiveByStop(int stopId, DayType dayType);
}
