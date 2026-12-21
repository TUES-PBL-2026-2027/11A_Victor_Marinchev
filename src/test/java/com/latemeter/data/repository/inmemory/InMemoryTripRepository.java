package com.latemeter.data.repository.inmemory;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Trip;

public final class InMemoryTripRepository implements TripRepository {

	private final InMemoryDatabase db;

	public InMemoryTripRepository(InMemoryDatabase db) {
		this.db = db;
	}

	@Override
	public Trip upsert(Trip trip) {
		if (!db.routes.containsKey(trip.routeId())) {
			throw InMemoryDatabase.foreignKeyViolation("No line with id " + trip.routeId());
		}
		int id = findByGtfsTripId(trip.gtfsTripId()).map(Trip::id).orElseGet(db::nextTripId);
		Trip saved = new Trip(id, trip.gtfsTripId(), trip.routeId(), trip.dayType(), trip.headsign(), trip.active());
		db.trips.put(id, saved);
		return saved;
	}

	@Override
	public int deactivateAllExcept(Set<String> gtfsTripIds) {
		int changed = 0;
		for (Trip trip : db.trips.values()) {
			if (trip.active() && !gtfsTripIds.contains(trip.gtfsTripId())) {
				db.trips.put(trip.id(), new Trip(trip.id(), trip.gtfsTripId(), trip.routeId(), trip.dayType(),
						trip.headsign(), false));
				changed++;
			}
		}
		return changed;
	}

	@Override
	public Optional<Trip> findByGtfsTripId(String gtfsTripId) {
		return db.trips.values().stream()
				.filter(t -> t.gtfsTripId().equals(gtfsTripId))
				.findFirst();
	}

	@Override
	public List<Trip> findByIds(Set<Integer> ids) {
		// Matches ORDER BY id: keys only grow, and LinkedHashMap keeps insertion order.
		return db.trips.values().stream()
				.filter(t -> ids.contains(t.id()))
				.toList();
	}

	@Override
	public List<Trip> findActiveByLine(LineKey line, DayType dayType) {
		return db.trips.values().stream()
				.filter(t -> t.active() && t.dayType() == dayType)
				.filter(t -> db.routes.get(t.routeId()).lineKey().equals(line))
				.toList();
	}
}
