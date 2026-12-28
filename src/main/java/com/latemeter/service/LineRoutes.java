package com.latemeter.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;

/**
 * The directions of a line, found from its timetable: ЦГМ gives no direction, so a direction is
 * the route most active trips of the day type follow. The heat map and the choice of a stop along
 * a route on the page use the same directions.
 */
public class LineRoutes {

	private final TripRepository trips;
	private final StopTimeRepository stopTimes;
	private final StopRepository stops;

	public LineRoutes(TripRepository trips, StopTimeRepository stopTimes, StopRepository stops) {
		this.trips = trips;
		this.stopTimes = stopTimes;
		this.stops = stops;
	}

	/** @return the most frequent route first; none if the line has no active trips of the day type */
	public List<LineRoute> routes(LineKey line, DayType dayType) {
		List<Variant> variants = directions(line, dayType);
		if (variants.isEmpty()) {
			return List.of();
		}
		Map<Integer, Stop> stopsById = stops
				.findByIds(variants.stream().flatMap(v -> v.stopIds().stream()).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Stop::id, Function.identity()));
		return variants.stream()
				.map(variant -> new LineRoute(variant.trips(), variant.stopIds().stream().map(stopsById::get).toList()))
				.toList();
	}

	/** The stops of a route variant in order, and how many active trips run it. */
	private record Variant(List<Integer> stopIds, int trips) {

		int lastStop() {
			return stopIds.getLast();
		}
	}

	/**
	 * The most frequent variant, then the most frequent one that ends at another stop. The two
	 * directions of a line end at different terminals, while its shorter trips usually end where
	 * one of them does.
	 */
	private List<Variant> directions(LineKey line, DayType dayType) {
		List<Trip> active = trips.findActiveByLine(line, dayType);
		if (active.isEmpty()) {
			return List.of();
		}
		List<Variant> byFrequency = variantsByFrequency(active);
		if (byFrequency.isEmpty()) {
			return List.of();
		}
		Variant first = byFrequency.getFirst();
		Optional<Variant> second = byFrequency.stream().filter(v -> v.lastStop() != first.lastStop()).findFirst();
		return second.map(v -> List.of(first, v)).orElseGet(() -> List.of(first));
	}

	private List<Variant> variantsByFrequency(List<Trip> active) {
		Map<Integer, List<Integer>> stopIdsByTrip = new LinkedHashMap<>();
		for (StopTime st : stopTimes.findByTrips(active.stream().map(Trip::id).collect(Collectors.toSet()))) {
			stopIdsByTrip.computeIfAbsent(st.tripId(), id -> new ArrayList<>()).add(st.stopId());
		}
		// Trips come in id order, and a stable sort keeps it on a tie: the result never changes by chance.
		Map<List<Integer>, Integer> counts = new LinkedHashMap<>();
		stopIdsByTrip.values().stream()
				.filter(stopIds -> stopIds.size() >= 2)
				.forEach(stopIds -> counts.merge(List.copyOf(stopIds), 1, Integer::sum));
		return counts.entrySet().stream()
				.map(e -> new Variant(e.getKey(), e.getValue()))
				.sorted(Comparator.comparingInt(Variant::trips).reversed())
				.toList();
	}
}
