package com.latemeter.service;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.DelayEstimator;

/**
 * Use case 3: for every trip at a stop, the scheduled time and the expected real one.
 * The Strategy context: the caller chooses the DelayEstimator, this class only uses it.
 */
public class RealisticScheduleService {

	static final int MINIMUM_OBSERVATIONS = 3;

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
	 * The rows are the active trips of the day type, ordered by scheduled time. The estimate
	 * comes from the observations in the period, including those of trips that are no longer
	 * in the timetable: the group is the line, the stop, the scheduled hour and the day type.
	 */
	public List<RealisticArrival> timetable(int stopId, DayType dayType, DateRange period,
			DelayEstimator estimator) {
		List<ScheduledVisit> visits = stopTimes.findActiveByStop(stopId, dayType);
		if (visits.isEmpty()) {
			return List.of();
		}
		Map<Group, List<Duration>> delays = delaysByGroup(stopId, dayType, period);
		Map<Group, DelayEstimate> estimates = new HashMap<>();
		return visits.stream()
				.map(visit -> {
					Group group = new Group(visit.route().lineKey(), visit.stopTime().scheduledArrival().clockHour());
					DelayEstimate estimate = estimates.computeIfAbsent(group,
							g -> DelayEstimate.of(delays.getOrDefault(g, List.of()), MINIMUM_OBSERVATIONS, estimator));
					return new RealisticArrival(group.line(), visit.trip().headsign(),
							visit.stopTime().scheduledArrival(), estimate);
				})
				.toList();
	}

	/** The stop and the day type are the same for every group here, so the key is line and hour. */
	private record Group(LineKey line, int hour) {
	}

	private Map<Group, List<Duration>> delaysByGroup(int stopId, DayType dayType, DateRange period) {
		List<ArrivalObservation> found = observations.findByStop(stopId, period.from(), period.to());
		if (found.isEmpty()) {
			return Map.of();
		}
		Map<Integer, Trip> tripsById = trips
				.findByIds(found.stream().map(ArrivalObservation::tripId).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Trip::id, Function.identity()));
		Map<Integer, LineKey> lines = routes.findAll().stream()
				.collect(Collectors.toMap(Route::id, Route::lineKey));
		return found.stream()
				// The day type of the trip, not of the date: 25:10 on a Friday stays WEEKDAY.
				.filter(o -> tripsById.get(o.tripId()).dayType() == dayType)
				.collect(Collectors.groupingBy(
						o -> new Group(lines.get(tripsById.get(o.tripId()).routeId()), o.scheduledArrival().clockHour()),
						Collectors.mapping(ArrivalObservation::delay, Collectors.toList())));
	}
}
