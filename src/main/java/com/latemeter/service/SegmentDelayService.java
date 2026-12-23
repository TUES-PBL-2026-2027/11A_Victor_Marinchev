package com.latemeter.service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.DelayEstimator;

/**
 * The heat map of a line: how much delay it adds between each two neighbouring stops of its
 * route, by scheduled hour. The added delay is the delay at a stop minus the delay at the
 * previous stop of the same trip on the same day. A stop with no arrival at all in the period,
 * between two that have some, is crossed by one segment between those two.
 */
public class SegmentDelayService {

	/** As in the other use cases: a median of one or two values is misleading. */
	static final int MINIMUM_OBSERVATIONS = 3;

	private static final int HOURS = 24;

	private final TripRepository trips;
	private final StopTimeRepository stopTimes;
	private final StopRepository stops;
	private final ArrivalObservationRepository observations;
	private final DelayEstimator estimator;

	/** @param estimator the median, as for the line statistics */
	public SegmentDelayService(TripRepository trips, StopTimeRepository stopTimes, StopRepository stops,
			ArrivalObservationRepository observations, DelayEstimator estimator) {
		this.trips = trips;
		this.stopTimes = stopTimes;
		this.stops = stops;
		this.observations = observations;
		this.estimator = estimator;
	}

	/**
	 * The route comes from the active trips of the day type. The delays come from every trip
	 * of the line in the period, inactive and shorter ones included, that passed the two stops
	 * one after the other.
	 */
	public LineSegments segments(LineKey line, DayType dayType, DateRange period) {
		List<LineRoute> routes = routes(line, dayType);
		if (routes.isEmpty()) {
			return new LineSegments(line, List.of());
		}
		Measured measured = measure(line, dayType, period);
		return new LineSegments(line, routes.stream().map(route -> direction(route, measured)).toList());
	}

	/**
	 * The directions of the heat map without the delays, so that a stop chosen along a route on
	 * the page is on the same route as on the map.
	 *
	 * @return the most frequent route first; none if the line has no active trips of the day type
	 */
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
	 * A stop is known by its id, not by the trip: a new timetable gives the trips new ids.
	 *
	 * @param viaStopId the stop in between, or null for neighbouring stops
	 */
	private record SegmentKey(int fromStopId, Integer viaStopId, int toStopId) {
	}

	/**
	 * @param added             by segment and by scheduled hour of arrival at its end
	 * @param stopsWithArrivals the stops with at least one arrival of the line in the period
	 */
	private record Measured(Map<SegmentKey, Map<Integer, List<Added>>> added, Set<Integer> stopsWithArrivals) {

		static final Measured NOTHING = new Measured(Map.of(), Set.of());

		boolean hasArrivals(Stop stop) {
			return stopsWithArrivals.contains(stop.id());
		}
	}

	private record TripStop(int tripId, int stopSequence) {
	}

	private record Seen(int tripId, int stopSequence, LocalDate serviceDate) {
	}

	/** The added delay of one trip run, with its arrival at the end of the segment. */
	private record Added(Duration delay, ArrivalObservation arrival) {
	}

	/**
	 * The most frequent variant, then the most frequent one that ends at another stop. ЦГМ
	 * gives no direction, but the two directions of a line end at different terminals, while
	 * its shorter trips usually end where one of them does.
	 */
	private List<Variant> directions(LineKey line, DayType dayType) {
		List<Trip> active = trips.findActiveByLine(line, dayType);
		if (active.isEmpty()) {
			return List.of();
		}
		Map<Integer, List<Integer>> stopIdsByTrip = new LinkedHashMap<>();
		for (StopTime st : stopTimes.findByTrips(active.stream().map(Trip::id).collect(Collectors.toSet()))) {
			stopIdsByTrip.computeIfAbsent(st.tripId(), id -> new ArrayList<>()).add(st.stopId());
		}
		// Trips come in id order, and a stable sort keeps it on a tie: the result never changes by chance.
		Map<List<Integer>, Integer> counts = new LinkedHashMap<>();
		stopIdsByTrip.values().stream()
				.filter(stopIds -> stopIds.size() >= 2)
				.forEach(stopIds -> counts.merge(List.copyOf(stopIds), 1, Integer::sum));
		List<Variant> byFrequency = counts.entrySet().stream()
				.map(e -> new Variant(e.getKey(), e.getValue()))
				.sorted(Comparator.comparingInt(Variant::trips).reversed())
				.toList();
		if (byFrequency.isEmpty()) {
			return List.of();
		}
		Variant first = byFrequency.getFirst();
		Optional<Variant> second = byFrequency.stream().filter(v -> v.lastStop() != first.lastStop()).findFirst();
		return second.map(v -> List.of(first, v)).orElseGet(() -> List.of(first));
	}

	/**
	 * Neighbouring stops of a trip count, and the two stops around one that was not seen on that
	 * run. Which of the two a segment uses is decided along the route: across a stop only when it
	 * has no arrival at all, otherwise the time since the last seen stop cannot be given to one
	 * segment and is left out.
	 */
	private Measured measure(LineKey line, DayType dayType, DateRange period) {
		List<ArrivalObservation> found = observations.findByLine(line, period.from(), period.to());
		if (found.isEmpty()) {
			return Measured.NOTHING;
		}
		// The day type of the trip, not of the date, as in the other use cases.
		Set<Integer> tripsOfDayType = trips
				.findByIds(found.stream().map(ArrivalObservation::tripId).collect(Collectors.toSet())).stream()
				.filter(t -> t.dayType() == dayType)
				.map(Trip::id)
				.collect(Collectors.toSet());
		if (tripsOfDayType.isEmpty()) {
			return Measured.NOTHING;
		}
		Map<TripStop, StopTime> stopTimeAt = new HashMap<>();
		Map<TripStop, StopTime> previousOf = new HashMap<>();
		StopTime previous = null;
		for (StopTime st : stopTimes.findByTrips(tripsOfDayType)) {
			TripStop key = new TripStop(st.tripId(), st.stopSequence());
			stopTimeAt.put(key, st);
			// Ordered by trip and sequence: the previous row is the previous stop, whatever its number.
			if (previous != null && previous.tripId() == st.tripId()) {
				previousOf.put(key, previous);
			}
			previous = st;
		}
		Map<Seen, ArrivalObservation> seen = found.stream()
				.filter(o -> tripsOfDayType.contains(o.tripId()))
				.collect(Collectors.toMap(o -> new Seen(o.tripId(), o.stopSequence(), o.serviceDate()),
						Function.identity()));

		Map<SegmentKey, Map<Integer, List<Added>>> added = new HashMap<>();
		Set<Integer> stopsWithArrivals = new HashSet<>();
		for (ArrivalObservation arrival : seen.values()) {
			TripStop at = new TripStop(arrival.tripId(), arrival.stopSequence());
			int stopId = stopTimeAt.get(at).stopId();
			stopsWithArrivals.add(stopId);
			StopTime before = previousOf.get(at);
			if (before == null) {
				continue;
			}
			ArrivalObservation atBefore = seen.get(new Seen(arrival.tripId(), before.stopSequence(), arrival.serviceDate()));
			if (atBefore != null) {
				add(added, new SegmentKey(before.stopId(), null, stopId), arrival, atBefore);
				continue;
			}
			StopTime twoBefore = previousOf.get(new TripStop(before.tripId(), before.stopSequence()));
			ArrivalObservation atTwoBefore = twoBefore == null ? null
					: seen.get(new Seen(arrival.tripId(), twoBefore.stopSequence(), arrival.serviceDate()));
			if (atTwoBefore != null) {
				add(added, new SegmentKey(twoBefore.stopId(), before.stopId(), stopId), arrival, atTwoBefore);
			}
		}
		return new Measured(added, stopsWithArrivals);
	}

	private static void add(Map<SegmentKey, Map<Integer, List<Added>>> added, SegmentKey segment,
			ArrivalObservation arrival, ArrivalObservation atStart) {
		added.computeIfAbsent(segment, key -> new HashMap<>())
				.computeIfAbsent(arrival.scheduledArrival().clockHour(), hour -> new ArrayList<>())
				.add(new Added(arrival.delay().minus(atStart.delay()), arrival));
	}

	/**
	 * Across a stop only when it has no arrival and both its neighbours have some: then it is
	 * never measured there, and its neighbours give an honest value. Never across two stops, and
	 * the first and the last stop, never measured, keep their own grey segments.
	 */
	private RouteDirection direction(LineRoute route, Measured measured) {
		List<Stop> along = route.stops();
		List<SegmentDelay> segments = new ArrayList<>();
		int at = 0;
		while (at < along.size() - 1) {
			boolean across = at + 2 < along.size() && !measured.hasArrivals(along.get(at + 1))
					&& measured.hasArrivals(along.get(at)) && measured.hasArrivals(along.get(at + 2));
			Stop from = along.get(at);
			Stop via = across ? along.get(at + 1) : null;
			Stop to = along.get(across ? at + 2 : at + 1);
			Map<Integer, List<Added>> byHour = measured.added()
					.getOrDefault(new SegmentKey(from.id(), via == null ? null : via.id(), to.id()), Map.of());
			List<HourlyDelay> hours = IntStream.range(0, HOURS)
					.mapToObj(hour -> hourly(hour, byHour.getOrDefault(hour, List.of())))
					.toList();
			SegmentDelay segment = new SegmentDelay(from, via, to, hours);
			segments.add(segment);
			at += segment.length();
		}
		return new RouteDirection(route.trips(), along, segments);
	}

	private HourlyDelay hourly(int hour, List<Added> inHour) {
		List<Duration> delays = inHour.stream().map(Added::delay).toList();
		return new HourlyDelay(hour, DelayEstimate.of(delays, MINIMUM_OBSERVATIONS, estimator),
				Coverage.of(inHour.stream().map(Added::arrival).toList()));
	}
}
