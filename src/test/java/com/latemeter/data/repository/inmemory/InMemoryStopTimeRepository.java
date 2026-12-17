package com.latemeter.data.repository.inmemory;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.inmemory.InMemoryDatabase.StopTimeKey;
import com.latemeter.model.DayType;
import com.latemeter.model.ScheduledVisit;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;

public final class InMemoryStopTimeRepository implements StopTimeRepository {

	private final InMemoryDatabase db;

	public InMemoryStopTimeRepository(InMemoryDatabase db) {
		this.db = db;
	}

	@Override
	public void upsertAll(Collection<StopTime> stopTimes) {
		for (StopTime st : stopTimes) {
			if (!db.trips.containsKey(st.tripId())) {
				throw InMemoryDatabase.foreignKeyViolation("No trip with id " + st.tripId());
			}
			if (!db.stops.containsKey(st.stopId())) {
				throw InMemoryDatabase.foreignKeyViolation("No stop with id " + st.stopId());
			}
			db.stopTimes.put(new StopTimeKey(st.tripId(), st.stopSequence()), st);
		}
	}

	@Override
	public Optional<StopTime> find(int tripId, int stopSequence) {
		return Optional.ofNullable(db.stopTimes.get(new StopTimeKey(tripId, stopSequence)));
	}

	@Override
	public List<StopTime> findByTrips(Set<Integer> tripIds) {
		return db.stopTimes.values().stream()
				.filter(st -> tripIds.contains(st.tripId()))
				.sorted(Comparator.comparingInt(StopTime::tripId).thenComparingInt(StopTime::stopSequence))
				.toList();
	}

	@Override
	public List<ScheduledVisit> findActiveByStop(int stopId, DayType dayType) {
		return db.stopTimes.values().stream()
				.filter(st -> st.stopId() == stopId)
				.map(st -> {
					Trip trip = db.trips.get(st.tripId());
					return new ScheduledVisit(db.routes.get(trip.routeId()), trip, st);
				})
				.filter(v -> v.trip().active() && v.trip().dayType() == dayType)
				.sorted(Comparator.comparing((ScheduledVisit v) -> v.stopTime().scheduledArrival())
						.thenComparingInt(v -> v.stopTime().tripId())
						.thenComparingInt(v -> v.stopTime().stopSequence()))
				.toList();
	}
}
