package com.latemeter.service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.latemeter.data.repository.ArrivalObservationRepository;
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

	private final LineRoutes routes;
	private final TripRepository trips;
	private final StopTimeRepository stopTimes;
	private final ArrivalObservationRepository observations;
	private final DelayEstimator estimator;

	/** @param estimator the median, as for the line statistics */
	public SegmentDelayService(LineRoutes routes, TripRepository trips, StopTimeRepository stopTimes,
			ArrivalObservationRepository observations, DelayEstimator estimator) {
		this.routes = routes;
		this.trips = trips;
		this.stopTimes = stopTimes;
		this.observations = observations;
		this.estimator = estimator;
	}

	/**
	 * The route comes from the active trips of the day type. The delays come from every trip
	 * of the line in the period, inactive and shorter ones included, that passed the two stops
	 * one after the other.
	 */
	public LineSegments segments(LineKey line, DayType dayType, DateRange period) {
		List<LineRoute> directions = routes.routes(line, dayType);
		if (directions.isEmpty()) {
			return new LineSegments(line, List.of());
		}
		Measured measured = measure(line, dayType, period);
		return new LineSegments(line, directions.stream().map(route -> direction(route, measured)).toList());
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

	/** The stop times of the measured trips, each with the one before it on its trip. */
	private record TripStops(Map<TripStop, StopTime> stopTimeAt, Map<TripStop, StopTime> previousOf) {

		/** @param ordered by trip and stop sequence, as the repository returns them */
		static TripStops of(List<StopTime> ordered) {
			Map<TripStop, StopTime> stopTimeAt = new HashMap<>();
			Map<TripStop, StopTime> previousOf = new HashMap<>();
			StopTime previous = null;
			for (StopTime st : ordered) {
				TripStop key = new TripStop(st.tripId(), st.stopSequence());
				stopTimeAt.put(key, st);
				// The previous row is the previous stop, whatever its number.
				if (previous != null && previous.tripId() == st.tripId()) {
					previousOf.put(key, previous);
				}
				previous = st;
			}
			return new TripStops(stopTimeAt, previousOf);
		}

		StopTime at(ArrivalObservation arrival) {
			return stopTimeAt.get(new TripStop(arrival.tripId(), arrival.stopSequence()));
		}

		/** @return null at the first stop of the trip */
		StopTime previous(StopTime stopTime) {
			return previousOf.get(new TripStop(stopTime.tripId(), stopTime.stopSequence()));
		}
	}

	/** One trip run at one stop. */
	private record Seen(int tripId, int stopSequence, LocalDate serviceDate) {

		static Seen of(ArrivalObservation arrival) {
			return new Seen(arrival.tripId(), arrival.stopSequence(), arrival.serviceDate());
		}

		/** The same run of the trip as the arrival, at another of its stops. */
		static Seen sameRun(ArrivalObservation arrival, StopTime stopTime) {
			return new Seen(arrival.tripId(), stopTime.stopSequence(), arrival.serviceDate());
		}
	}

	/** The added delay of one trip run, with its arrival at the end of the segment. */
	private record Added(Duration delay, ArrivalObservation arrival) {
	}

	private Measured measure(LineKey line, DayType dayType, DateRange period) {
		List<ArrivalObservation> found = observations.findByLine(line, period.from(), period.to());
		// The day type of the trip, not of the date, as in the other use cases.
		Set<Integer> tripsOfDayType = ObservedTrips.byId(trips, found).values().stream()
				.filter(t -> t.dayType() == dayType)
				.map(Trip::id)
				.collect(Collectors.toSet());
		if (tripsOfDayType.isEmpty()) {
			return Measured.NOTHING;
		}
		TripStops tripStops = TripStops.of(stopTimes.findByTrips(tripsOfDayType));
		Map<Seen, ArrivalObservation> seen = found.stream()
				.filter(o -> tripsOfDayType.contains(o.tripId()))
				.collect(Collectors.toMap(Seen::of, Function.identity()));

		Map<SegmentKey, Map<Integer, List<Added>>> added = new HashMap<>();
		Set<Integer> stopsWithArrivals = new HashSet<>();
		for (ArrivalObservation arrival : seen.values()) {
			stopsWithArrivals.add(tripStops.at(arrival).stopId());
			addSegmentEndingAt(arrival, tripStops, seen, added);
		}
		return new Measured(added, stopsWithArrivals);
	}

	/**
	 * Neighbouring stops of a trip count, and the two stops around one that was not seen on that
	 * run. Which of the two a segment uses is decided along the route: across a stop only when it
	 * has no arrival at all, otherwise the time since the last seen stop cannot be given to one
	 * segment and is left out.
	 */
	private static void addSegmentEndingAt(ArrivalObservation arrival, TripStops tripStops,
			Map<Seen, ArrivalObservation> seen, Map<SegmentKey, Map<Integer, List<Added>>> added) {
		StopTime at = tripStops.at(arrival);
		StopTime before = tripStops.previous(at);
		if (before == null) {
			return;
		}
		ArrivalObservation atBefore = seen.get(Seen.sameRun(arrival, before));
		if (atBefore != null) {
			add(added, new SegmentKey(before.stopId(), null, at.stopId()), arrival, atBefore);
			return;
		}
		StopTime twoBefore = tripStops.previous(before);
		ArrivalObservation atTwoBefore = twoBefore == null ? null : seen.get(Seen.sameRun(arrival, twoBefore));
		if (atTwoBefore != null) {
			add(added, new SegmentKey(twoBefore.stopId(), before.stopId(), at.stopId()), arrival, atTwoBefore);
		}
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
			SegmentDelay segment = new SegmentDelay(from, via, to, HourlyDelay.allHours(byHour, this::hourly));
			segments.add(segment);
			at += segment.length();
		}
		return new RouteDirection(route.trips(), along, segments);
	}

	private HourlyDelay hourly(int hour, List<Added> inHour) {
		List<Duration> delays = inHour.stream().map(Added::delay).toList();
		return new HourlyDelay(hour, DelayEstimate.of(delays, estimator),
				Coverage.of(inHour.stream().map(Added::arrival).toList()));
	}
}
