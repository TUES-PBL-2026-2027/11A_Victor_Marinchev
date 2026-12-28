package com.latemeter.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.data.repository.RouteRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.ScheduledVisit;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.DelayEstimator;

/**
 * Use case 3: for every trip at a stop, the scheduled time and the expected real one.
 * The Strategy context: the caller chooses the DelayEstimator, this class only uses it.
 */
public class RealisticScheduleService {

	private static final BinaryOperator<ArrivalObservation> EARLIER = BinaryOperator
			.minBy(Comparator.comparing(ArrivalObservation::actualArrival));

	private final StopTimeRepository stopTimes;
	private final ArrivalObservationRepository observations;
	private final TripRepository trips;
	private final RouteRepository routes;

	public RealisticScheduleService(StopTimeRepository stopTimes, ArrivalObservationRepository observations,
			TripRepository trips, RouteRepository routes) {
		this.stopTimes = stopTimes;
		this.observations = observations;
		this.trips = trips;
		this.routes = routes;
	}

	/**
	 * The rows are the active trips of the day type, ordered by scheduled time. A row is
	 * estimated only from its own trip (line, stop, scheduled clock time, day type), one arrival
	 * per day of the period: OK from 3 days, FEW_DATA from 1 or 2. Observations of trips that are
	 * no longer in the timetable count too. A row without any day says why, if the data can tell.
	 */
	public List<RealisticArrival> timetable(int stopId, DayType dayType, DateRange period,
			DelayEstimator estimator) {
		List<ScheduledVisit> visits = stopTimes.findActiveByStop(stopId, dayType);
		if (visits.isEmpty()) {
			return List.of();
		}
		Map<TripKey, List<ArrivalObservation>> byTrip = firstArrivalPerDay(observed(stopId, dayType, period));
		Map<TripKey, DelayEstimate> estimates = new HashMap<>();
		Function<ScheduledVisit, DelayEstimate> estimateOf = visit -> estimates.computeIfAbsent(TripKey.of(visit),
				key -> estimate(byTrip.getOrDefault(key, List.of()), estimator));
		Set<LineKey> measuredHere = byTrip.keySet().stream().map(TripKey::line).collect(Collectors.toSet());
		Map<StopTime, NoDataReason> reasons = noDataReasons(
				visits.stream().filter(visit -> estimateOf.apply(visit).observations() == 0).toList(), measuredHere,
				period);
		return visits.stream()
				.map(visit -> new RealisticArrival(visit.route().lineKey(), visit.trip().headsign(),
						visit.stopTime().scheduledArrival(), estimateOf.apply(visit), reasons.get(visit.stopTime())))
				.toList();
	}

	/**
	 * Reads only the stop times and the arrivals of these trips, not of their whole lines. A stop
	 * without positions is told apart from a missed arrival by the stops just before and after.
	 *
	 * @param measuredHere the lines with any arrival at this stop in the period
	 */
	private Map<StopTime, NoDataReason> noDataReasons(List<ScheduledVisit> unmeasured, Set<LineKey> measuredHere,
			DateRange period) {
		if (unmeasured.isEmpty()) {
			return Map.of();
		}
		Set<Integer> tripIds = unmeasured.stream().map(visit -> visit.trip().id()).collect(Collectors.toSet());
		Map<Integer, List<StopTime>> routesOf = stopTimes.findByTrips(tripIds).stream()
				.collect(Collectors.groupingBy(StopTime::tripId));
		Map<Integer, Set<Integer>> seenAt = observations.findByTrips(tripIds, period.from(), period.to()).stream()
				.collect(Collectors.groupingBy(ArrivalObservation::tripId,
						Collectors.mapping(ArrivalObservation::stopSequence, Collectors.toSet())));
		Map<StopTime, NoDataReason> reasons = new HashMap<>();
		for (ScheduledVisit visit : unmeasured) {
			NoDataReason reason = reasonFor(visit, routesOf.get(visit.trip().id()),
					seenAt.getOrDefault(visit.trip().id(), Set.of()), measuredHere.contains(visit.route().lineKey()));
			if (reason != null) {
				reasons.put(visit.stopTime(), reason);
			}
		}
		return reasons;
	}

	/**
	 * @param route          the stop times of the visit's trip, in order
	 * @param seen           the stop sequences where the trip has arrivals in the period
	 * @param lineMeasuredHere whether any trip of the line has an arrival at this stop
	 * @return null if the data cannot tell
	 */
	private static NoDataReason reasonFor(ScheduledVisit visit, List<StopTime> route, Set<Integer> seen,
			boolean lineMeasuredHere) {
		int at = IntStream.range(0, route.size())
				.filter(i -> route.get(i).stopSequence() == visit.stopTime().stopSequence())
				.findFirst()
				.orElseThrow();
		if (at == 0) {
			return NoDataReason.FIRST_STOP;
		}
		if (at == route.size() - 1) {
			return NoDataReason.LAST_STOP;
		}
		if (!lineMeasuredHere && seen.contains(route.get(at - 1).stopSequence())
				&& seen.contains(route.get(at + 1).stopSequence())) {
			return NoDataReason.STOP_NOT_MEASURED;
		}
		return seen.isEmpty() ? null : NoDataReason.MEASURED_ELSEWHERE;
	}

	/**
	 * One trip at the stop, day by day, for the chart of the page. The trip is found by its
	 * line and scheduled clock time, so its days under older trip ids are included. Its
	 * estimate is the one of its row in the timetable.
	 *
	 * @param time the scheduled time on the clock: a trip at 25:10 is 01:10
	 */
	public TripHistory history(int stopId, LineKey line, LocalTime time, DayType dayType, DateRange period,
			DelayEstimator estimator) {
		List<ArrivalObservation> days = firstArrivalPerDay(observed(stopId, dayType, period))
				.getOrDefault(new TripKey(line, time), List.of());
		return new TripHistory(days, estimate(days, estimator));
	}

	private static DelayEstimate estimate(List<ArrivalObservation> days, DelayEstimator estimator) {
		return DelayEstimate.allowingFew(days.stream().map(ArrivalObservation::delay).toList(), estimator);
	}

	/** The stop and the day type are the same for every key here. */
	private record TripKey(LineKey line, LocalTime clockTime) {

		static TripKey of(ScheduledVisit visit) {
			return new TripKey(visit.route().lineKey(), visit.stopTime().scheduledArrival().clockTime());
		}
	}

	private record Seen(LineKey line, ArrivalObservation observation) {

		TripKey trip() {
			return new TripKey(line, observation.scheduledArrival().clockTime());
		}
	}

	/**
	 * Two vehicles can share a trip key on the same day (tram 22 runs a short and a full trip
	 * together); the first arrival is kept, so that every day counts once.
	 *
	 * @return the arrivals of each trip, ordered by service date
	 */
	private static Map<TripKey, List<ArrivalObservation>> firstArrivalPerDay(List<Seen> seen) {
		Map<TripKey, Map<LocalDate, ArrivalObservation>> first = new HashMap<>();
		for (Seen s : seen) {
			first.computeIfAbsent(s.trip(), key -> new TreeMap<>())
					.merge(s.observation().serviceDate(), s.observation(), EARLIER);
		}
		Map<TripKey, List<ArrivalObservation>> result = new HashMap<>();
		first.forEach((key, byDate) -> result.put(key, List.copyOf(byDate.values())));
		return result;
	}

	private List<Seen> observed(int stopId, DayType dayType, DateRange period) {
		List<ArrivalObservation> found = observations.findByStop(stopId, period.from(), period.to());
		if (found.isEmpty()) {
			return List.of();
		}
		Map<Integer, Trip> tripsById = ObservedTrips.byId(trips, found);
		Map<Integer, LineKey> lines = routes.findAll().stream()
				.collect(Collectors.toMap(Route::id, Route::lineKey));
		return found.stream()
				// The day type of the trip, not of the date: 25:10 on a Friday stays WEEKDAY.
				.filter(o -> tripsById.get(o.tripId()).dayType() == dayType)
				.map(o -> new Seen(lines.get(tripsById.get(o.tripId()).routeId()), o))
				.toList();
	}
}
