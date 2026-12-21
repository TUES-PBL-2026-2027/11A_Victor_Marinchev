package com.latemeter.service;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Trip;
import com.latemeter.service.estimation.DelayEstimator;

/** Use case 2: the typical delay of a line by scheduled hour, separately for weekdays and weekends. */
public class DelayStatisticsService {

	/** As in use cases 3 and 4: a median of one or two delays is misleading. */
	static final int MINIMUM_OBSERVATIONS = 3;

	private static final int HOURS = 24;

	private final ArrivalObservationRepository observations;
	private final TripRepository trips;
	private final DelayEstimator estimator;

	/** @param estimator the median, as agreed for this use case */
	public DelayStatisticsService(ArrivalObservationRepository observations, TripRepository trips,
			DelayEstimator estimator) {
		this.observations = observations;
		this.trips = trips;
		this.estimator = estimator;
	}

	/** Always all 24 hours for each day type; an hour with fewer than 3 observations is NOT_ENOUGH_DATA. */
	public LineStatistics lineStatistics(LineKey line, DateRange period) {
		List<ArrivalObservation> found = observations.findByLine(line, period.from(), period.to());
		Map<Integer, DayType> dayTypes = dayTypesOfTrips(found);

		// The day type of the trip, not of the date: 25:10 on a Friday stays WEEKDAY, in hour 1.
		Map<DayType, Map<Integer, List<ArrivalObservation>>> grouped = found.stream()
				.collect(Collectors.groupingBy(o -> dayTypes.get(o.tripId()),
						Collectors.groupingBy(o -> o.scheduledArrival().clockHour())));

		Map<DayType, List<HourlyDelay>> byDayType = new EnumMap<>(DayType.class);
		for (DayType dayType : DayType.values()) {
			Map<Integer, List<ArrivalObservation>> byHour = grouped.getOrDefault(dayType, Map.of());
			byDayType.put(dayType, IntStream.range(0, HOURS)
					.mapToObj(hour -> hourly(hour, byHour.getOrDefault(hour, List.of())))
					.toList());
		}
		return new LineStatistics(line, byDayType);
	}

	private HourlyDelay hourly(int hour, List<ArrivalObservation> inHour) {
		List<Duration> delays = inHour.stream().map(ArrivalObservation::delay).toList();
		return new HourlyDelay(hour, DelayEstimate.of(delays, MINIMUM_OBSERVATIONS, estimator), Coverage.of(inHour));
	}

	private Map<Integer, DayType> dayTypesOfTrips(List<ArrivalObservation> found) {
		if (found.isEmpty()) {
			return Map.of();
		}
		return trips.findByIds(found.stream().map(ArrivalObservation::tripId).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Trip::id, Trip::dayType));
	}
}
