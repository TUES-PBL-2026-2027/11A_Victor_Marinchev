package com.latemeter.data.repository.inmemory;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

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

	@Override
	public List<Stop> searchActive(String query, int limit) {
		String lower = query.toLowerCase(Locale.ROOT);
		Set<Integer> active = db.stopTimes.values().stream()
				.filter(st -> db.trips.get(st.tripId()).active())
				.map(st -> st.stopId())
				.collect(Collectors.toSet());
		Predicate<Stop> codeMatches = s -> s.code() != null && s.code().toLowerCase(Locale.ROOT).equals(lower);
		return db.stops.values().stream()
				.filter(s -> active.contains(s.id()))
				.filter(s -> codeMatches.test(s) || s.name().toLowerCase(Locale.ROOT).contains(lower))
				.sorted(Comparator.comparing((Stop s) -> !codeMatches.test(s))
						.thenComparing(Stop::name)
						.thenComparing(Stop::id))
				.limit(limit)
				.toList();
	}
}
