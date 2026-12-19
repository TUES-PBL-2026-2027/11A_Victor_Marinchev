package com.latemeter.data.repository.inmemory;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.latemeter.data.repository.StopRepository;
import com.latemeter.model.Stop;

public final class InMemoryStopRepository implements StopRepository {

	private final InMemoryDatabase db;

	public InMemoryStopRepository(InMemoryDatabase db) {
		this.db = db;
	}

	@Override
	public Stop upsert(Stop stop) {
		int id = db.stops.values().stream()
				.filter(s -> s.gtfsStopId().equals(stop.gtfsStopId()))
				.map(Stop::id)
				.findFirst()
				.orElseGet(db::nextStopId);
		Stop saved = new Stop(id, stop.gtfsStopId(), stop.code(), stop.name(), stop.latitude(), stop.longitude());
		db.stops.put(id, saved);
		return saved;
	}

	@Override
	public List<Stop> findByCode(String code) {
		// Matches ORDER BY id: keys only grow, and LinkedHashMap keeps insertion order.
		return db.stops.values().stream()
				.filter(s -> Objects.equals(s.code(), code))
				.toList();
	}

	@Override
	public List<Stop> findByIds(Set<Integer> ids) {
		return db.stops.values().stream()
				.filter(s -> ids.contains(s.id()))
				.toList();
	}
}
