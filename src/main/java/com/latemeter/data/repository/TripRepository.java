package com.latemeter.data.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Trip;

/** Trips are never deleted; they become inactive. */
public interface TripRepository {

	/**
	 * Updates the existing trip, including active, if its GTFS id is already stored.
	 *
	 * @return the trip with its internal key
	 */
	Trip upsert(Trip trip);

	/**
	 * Deactivates all active trips whose GTFS id is missing from the new timetable.
	 *
	 * @return how many trips became inactive
	 */
	int deactivateAllExcept(Set<String> gtfsTripIds);

	/** Finds the trip by the id that comes in the real-time data. */
	Optional<Trip> findByGtfsTripId(String gtfsTripId);

	/** Ordered by id; inactive trips too, unknown ids are left out. */
	List<Trip> findByIds(Set<Integer> ids);

	/** Only active trips of the line and day type, ordered by id. */
	List<Trip> findActiveByLine(LineKey line, DayType dayType);
}
