package com.latemeter.service;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.latemeter.model.StopTime;

/**
 * Known trips that came back different, by internal key. The delay of an old
 * observation is computed from stop_times, so such a change would alter history.
 */
record TimetableChanges(Set<Integer> tripsWithChangedTimes, Set<Integer> tripsWithMissingStops) {

	private record Position(int tripId, int stopSequence) {

		static Position of(StopTime stopTime) {
			return new Position(stopTime.tripId(), stopTime.stopSequence());
		}
	}

	static TimetableChanges between(Collection<StopTime> stored, Collection<StopTime> incoming) {
		Map<Position, StopTime> incomingByPosition = incoming.stream()
				.collect(Collectors.toMap(Position::of, Function.identity(), (first, second) -> second));
		Set<Integer> changedTimes = new TreeSet<>();
		Set<Integer> missingStops = new TreeSet<>();
		for (StopTime old : stored) {
			StopTime current = incomingByPosition.get(Position.of(old));
			if (current == null || current.stopId() != old.stopId()) {
				missingStops.add(old.tripId());
			}
			else if (!current.scheduledArrival().equals(old.scheduledArrival())) {
				changedTimes.add(old.tripId());
			}
		}
		return new TimetableChanges(changedTimes, missingStops);
	}
}
