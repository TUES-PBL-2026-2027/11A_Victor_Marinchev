package com.latemeter.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.latemeter.data.feed.FeedStopTime;
import com.latemeter.data.feed.FeedTrip;
import com.latemeter.data.feed.InvalidScheduleException;
import com.latemeter.data.feed.Schedule;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.Stop;

/** Decides which part of the published timetable the project needs. */
public class ScheduleSelector {

	/**
	 * The feed also holds timetables for months ahead. Importing them would show
	 * several timetables of the same line on top of each other. A shorter window lost the
	 * weekday trips over the holidays: they run on 23 December and next on 4 January.
	 */
	private static final int DAYS_AHEAD = 30;

	/**
	 * Special timetables have 1–3 dates (1 January; 29–31 December), regular ones dozens.
	 * Imported, a special one shows up among the regular trips of its day type.
	 */
	private static final int MIN_SERVICE_DATES = 5;

	private final Set<LineKey> trackedLines;
	private final Supplier<DateRange> window;

	/** The normal import: services that run from today to 29 days ahead, checked at every import. */
	public ScheduleSelector(Collection<LineKey> trackedLines, Clock clock) {
		this(trackedLines, () -> {
			LocalDate today = LocalDate.now(clock);
			return new DateRange(today, today.plusDays(DAYS_AHEAD - 1));
		});
	}

	/**
	 * The demo: services that run on the recorded days. The normal 30-day window from the end
	 * of a recording would leave out the services of its first days.
	 */
	public static ScheduleSelector forDays(Collection<LineKey> trackedLines, DateRange days) {
		return new ScheduleSelector(trackedLines, () -> days);
	}

	private ScheduleSelector(Collection<LineKey> trackedLines, Supplier<DateRange> window) {
		this.trackedLines = Set.copyOf(trackedLines);
		this.window = window;
	}

	/** @throws InvalidScheduleException if there is nothing to import or the data is incomplete */
	public SelectedSchedule select(Schedule schedule) {
		List<Route> trackedRoutes = schedule.routes().stream()
				.filter(route -> trackedLines.contains(route.lineKey()))
				.toList();
		List<FeedTrip> allTrips = schedule.trips(distinct(trackedRoutes, Route::gtfsRouteId));
		Map<String, Set<LocalDate>> serviceDates = schedule.serviceDates(distinct(allTrips, FeedTrip::serviceId));
		Map<String, DayType> dayTypes = dayTypesOfRegularServices(serviceDates);
		List<FeedTrip> runningTrips = allTrips.stream()
				.filter(trip -> dayTypes.containsKey(trip.serviceId()))
				.toList();
		List<FeedStopTime> stopTimes = schedule.stopTimes(distinct(runningTrips, FeedTrip::gtfsTripId));

		Set<String> tripsWithStops = distinct(stopTimes, FeedStopTime::gtfsTripId);
		List<FeedTrip> trips = runningTrips.stream()
				.filter(trip -> tripsWithStops.contains(trip.gtfsTripId()))
				.toList();
		if (trips.isEmpty()) {
			throw new InvalidScheduleException("The timetable has no trips for any of the tracked lines");
		}
		Set<String> routesWithTrips = distinct(trips, FeedTrip::gtfsRouteId);
		List<Route> routes = trackedRoutes.stream()
				.filter(route -> routesWithTrips.contains(route.gtfsRouteId()))
				.toList();
		return new SelectedSchedule(routes, stopsOf(stopTimes, schedule), trips, dayTypes,
				dayTypesByDate(distinct(trips, FeedTrip::serviceId), serviceDates, dayTypes), stopTimes,
				missingLines(routes));
	}

	/** All dates of the imported services, not only the window: the demo's "today" may be any of them. */
	private static Map<LocalDate, Set<DayType>> dayTypesByDate(Set<String> importedServices,
			Map<String, Set<LocalDate>> serviceDates, Map<String, DayType> dayTypes) {
		Map<LocalDate, Set<DayType>> byDate = new HashMap<>();
		for (String serviceId : importedServices) {
			for (LocalDate date : serviceDates.get(serviceId)) {
				byDate.computeIfAbsent(date, day -> EnumSet.noneOf(DayType.class)).add(dayTypes.get(serviceId));
			}
		}
		return byDate;
	}

	private Map<String, DayType> dayTypesOfRegularServices(Map<String, Set<LocalDate>> serviceDates) {
		DateRange days = window.get();
		Map<String, DayType> dayTypes = new HashMap<>();
		serviceDates.forEach((serviceId, dates) -> {
			boolean runsInWindow = dates.stream()
					.anyMatch(date -> !date.isBefore(days.from()) && !date.isAfter(days.to()));
			if (runsInWindow && dates.size() >= MIN_SERVICE_DATES) {
				dayTypes.put(serviceId, DayType.ofMajority(dates));
			}
		});
		return dayTypes;
	}

	private static List<Stop> stopsOf(List<FeedStopTime> stopTimes, Schedule schedule) {
		Set<String> usedIds = distinct(stopTimes, FeedStopTime::gtfsStopId);
		List<Stop> stops = schedule.stops(usedIds);
		if (!distinct(stops, Stop::gtfsStopId).equals(usedIds)) {
			throw new InvalidScheduleException("stop_times.txt uses stops that are missing from stops.txt");
		}
		return stops;
	}

	private List<LineKey> missingLines(List<Route> importedRoutes) {
		Set<LineKey> imported = distinct(importedRoutes, Route::lineKey);
		return trackedLines.stream().filter(line -> !imported.contains(line)).toList();
	}

	private static <T, K> Set<K> distinct(Collection<T> items, Function<T, K> key) {
		return items.stream().map(key).collect(Collectors.toSet());
	}
}
