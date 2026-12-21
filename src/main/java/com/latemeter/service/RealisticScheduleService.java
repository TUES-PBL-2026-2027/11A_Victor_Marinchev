package com.latemeter.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.DelayEstimator;

/**
 * Use case 3: for every trip at a stop, the scheduled time and the expected real one.
 * The Strategy context: the caller chooses the DelayEstimator, this class only uses it.
 */
public class RealisticScheduleService {

	static final int MINIMUM_OBSERVATIONS = 3;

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
	 * estimated from its own trip (line, stop, scheduled clock time, day type) on every day of
	 * the period; with fewer than 3 days, from its line, stop, scheduled hour and day type.
	 * Observations of trips that are no longer in the timetable count too.
	 */
	public List<RealisticArrival> timetable(int stopId, DayType dayType, DateRange period,
			DelayEstimator estimator) {
		List<ScheduledVisit> visits = stopTimes.findActiveByStop(stopId, dayType);
		if (visits.isEmpty()) {
			return List.of();
		}
		List<Seen> seen = observed(stopId, dayType, period);
		Map<TripKey, List<ArrivalObservation>> byTrip = firstArrivalPerDay(seen);
		Map<HourKey, List<Duration>> byHour = seen.stream()
				.collect(Collectors.groupingBy(Seen::hour,
						Collectors.mapping(s -> s.observation().delay(), Collectors.toList())));
		Map<TripKey, DelayEstimate> tripEstimates = new HashMap<>();
		Map<HourKey, DelayEstimate> hourEstimates = new HashMap<>();
		return visits.stream()
				.map(visit -> {
					LineKey line = visit.route().lineKey();
					ServiceTime scheduled = visit.stopTime().scheduledArrival();
					DelayEstimate ofTrip = tripEstimates.computeIfAbsent(new TripKey(line, scheduled.clockTime()),
							key -> DelayEstimate.of(delays(byTrip.getOrDefault(key, List.of())), MINIMUM_OBSERVATIONS,
									estimator));
					if (ofTrip.status() == EstimateStatus.OK) {
						return new RealisticArrival(line, visit.trip().headsign(), scheduled, ofTrip, EstimateBasis.TRIP);
					}
					DelayEstimate ofHour = hourEstimates.computeIfAbsent(new HourKey(line, scheduled.clockHour()),
							key -> DelayEstimate.of(byHour.getOrDefault(key, List.of()), MINIMUM_OBSERVATIONS, estimator));
					EstimateBasis basis = ofHour.status() == EstimateStatus.OK ? EstimateBasis.HOUR : null;
					return new RealisticArrival(line, visit.trip().headsign(), scheduled, ofHour, basis);
				})
				.toList();
	}

	/**
	 * One trip at the stop, day by day, for the chart of the page. The trip is found by its
	 * line and scheduled clock time, so its days under older trip ids are included.
	 *
	 * @param time the scheduled time on the clock: a trip at 25:10 is 01:10
	 */
	public TripHistory history(int stopId, LineKey line, LocalTime time, DayType dayType, DateRange period,
			DelayEstimator estimator) {
		List<ArrivalObservation> days = firstArrivalPerDay(observed(stopId, dayType, period))
				.getOrDefault(new TripKey(line, time), List.of());
		return new TripHistory(days, DelayEstimate.of(delays(days), MINIMUM_OBSERVATIONS, estimator));
	}

	/** The stop and the day type are the same for every key here. */
	private record TripKey(LineKey line, LocalTime clockTime) {
	}

	private record HourKey(LineKey line, int hour) {
	}

	private record Seen(LineKey line, ArrivalObservation observation) {

		TripKey trip() {
			return new TripKey(line, observation.scheduledArrival().clockTime());
		}

		HourKey hour() {
			return new HourKey(line, observation.scheduledArrival().clockHour());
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

	private static List<Duration> delays(List<ArrivalObservation> found) {
		return found.stream().map(ArrivalObservation::delay).toList();
	}

	private List<Seen> observed(int stopId, DayType dayType, DateRange period) {
		List<ArrivalObservation> found = observations.findByStop(stopId, period.from(), period.to());
		if (found.isEmpty()) {
			return List.of();
		}
		Map<Integer, Trip> tripsById = trips
				.findByIds(found.stream().map(ArrivalObservation::tripId).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Trip::id, Function.identity()));
		Map<Integer, LineKey> lines = routes.findAll().stream()
				.collect(Collectors.toMap(Route::id, Route::lineKey));
		return found.stream()
				// The day type of the trip, not of the date: 25:10 on a Friday stays WEEKDAY.
				.filter(o -> tripsById.get(o.tripId()).dayType() == dayType)
				.map(o -> new Seen(lines.get(tripsById.get(o.tripId()).routeId()), o))
				.toList();
	}
}
