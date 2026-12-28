package com.latemeter.service;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.Trip;

/**
 * The trips of a group of observations. The analyses take the day type from the trip, not from
 * the date: 25:10 on a Friday stays WEEKDAY.
 */
final class ObservedTrips {

	private ObservedTrips() {
	}

	/** @return the trip of every observation by its id; empty without observations */
	static Map<Integer, Trip> byId(TripRepository trips, Collection<ArrivalObservation> observations) {
		if (observations.isEmpty()) {
			return Map.of();
		}
		return trips.findByIds(observations.stream().map(ArrivalObservation::tripId).collect(Collectors.toSet()))
				.stream()
				.collect(Collectors.toMap(Trip::id, Function.identity()));
	}
}
