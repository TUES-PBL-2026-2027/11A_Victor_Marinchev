package com.latemeter.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.latemeter.data.repository.StopRepository;
import com.latemeter.model.Stop;

/** Finding the stops of the tracked lines, for choosing one on the page. */
public class StopService {

	private final StopRepository stops;

	public StopService(StopRepository stops) {
		this.stops = stops;
	}

	/**
	 * Only stops of active trips: the import keeps only the tracked lines, so these are the
	 * stops where a timetable can be shown.
	 */
	public List<Stop> search(String query, int limit) {
		return stops.searchActive(query.strip(), limit);
	}

	public Optional<Stop> find(int id) {
		return stops.findByIds(Set.of(id)).stream().findFirst();
	}
}
