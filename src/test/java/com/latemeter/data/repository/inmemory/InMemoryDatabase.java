package com.latemeter.data.repository.inmemory;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;

import com.latemeter.model.Route;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;

/**
 * One instance is passed to all InMemory*Repository classes, so that they see the
 * same data, as the JDBC versions see the same tables. Keys are assigned per
 * table, like IDENTITY in PostgreSQL. For tests only; not thread-safe.
 */
public final class InMemoryDatabase {

	record StopTimeKey(int tripId, int stopSequence) {
	}

	record ObservationKey(int tripId, int stopSequence, LocalDate serviceDate) {
	}

	/** Only the columns of arrival_observations; the scheduled time is read from stopTimes. */
	record StoredObservation(long id, Instant actualArrival) {
	}

	final Map<Integer, Route> routes = new LinkedHashMap<>();
	final Map<Integer, Stop> stops = new LinkedHashMap<>();
	final Map<Integer, Trip> trips = new LinkedHashMap<>();
	final Map<StopTimeKey, StopTime> stopTimes = new LinkedHashMap<>();
	final Map<ObservationKey, StoredObservation> observations = new LinkedHashMap<>();

	private int nextRouteId = 1;
	private int nextStopId = 1;
	private int nextTripId = 1;
	private long nextObservationId = 1;

	int nextRouteId() {
		return nextRouteId++;
	}

	int nextStopId() {
		return nextStopId++;
	}

	int nextTripId() {
		return nextTripId++;
	}

	long nextObservationId() {
		return nextObservationId++;
	}

	/** Spring translates a foreign key violation in PostgreSQL to the same exception. */
	static DataIntegrityViolationException foreignKeyViolation(String message) {
		return new DataIntegrityViolationException(message);
	}
}
