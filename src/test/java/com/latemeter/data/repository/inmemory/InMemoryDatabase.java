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
 * „Базата“ на хранилищата в паметта: една инстанция се подава на всички
 * InMemory*Repository, за да виждат едни и същи данни, както JDBC версиите
 * виждат едни и същи таблици. Ключовете се раздават поотделно за всяка таблица,
 * като IDENTITY в PostgreSQL. Само за тестове, не е thread-safe.
 */
public final class InMemoryDatabase {

	record StopTimeKey(int tripId, int stopSequence) {
	}

	record ObservationKey(int tripId, int stopSequence, LocalDate serviceDate) {
	}

	/** Само колоните на arrival_observations; часът по разписание се чете от stopTimes. */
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

	/** Като нарушен външен ключ в PostgreSQL: Spring го превежда до същото изключение. */
	static DataIntegrityViolationException foreignKeyViolation(String message) {
		return new DataIntegrityViolationException(message);
	}
}
