package com.latemeter.data.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.LineKey;

/**
 * The repository does not compute the delay. The returned observations carry the
 * scheduled time from stop_times, and the delay comes only from
 * {@link ArrivalObservation#delay()}, so that the same GTFS rule applies everywhere.
 */
public interface ArrivalObservationRepository {

	/**
	 * If there is already an observation for the same trip, stop sequence and day,
	 * the new one is skipped. scheduledArrival is not stored: it is always read
	 * from stop_times.
	 *
	 * @return true if a new row was stored; false for a duplicate
	 */
	boolean save(ArrivalObservation observation);

	/** Both dates are inclusive; observations of inactive trips are returned too. */
	List<ArrivalObservation> findByLine(LineKey line, LocalDate from, LocalDate to);

	/** Both dates are inclusive. */
	List<ArrivalObservation> findByStop(int stopId, LocalDate from, LocalDate to);

	/** Both dates are inclusive; every stop of the trips. */
	List<ArrivalObservation> findByTrips(Set<Integer> tripIds, LocalDate from, LocalDate to);
}
