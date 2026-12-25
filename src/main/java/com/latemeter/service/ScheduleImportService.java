package com.latemeter.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.FeedTrip;
import com.latemeter.data.feed.InvalidScheduleException;
import com.latemeter.data.feed.Schedule;
import com.latemeter.data.feed.ScheduleSource;
import com.latemeter.data.repository.RouteRepository;
import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.Route;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;

/** Brings the stored timetable up to date with the published one. */
public class ScheduleImportService {

	private final ScheduleSource source;
	private final ScheduleSelector selector;
	private final RouteRepository routes;
	private final StopRepository stops;
	private final TripRepository trips;
	private final StopTimeRepository stopTimes;
	private final TransactionOperations transaction;
	private final ServiceCalendar calendar;

	public ScheduleImportService(ScheduleSource source, ScheduleSelector selector, RouteRepository routes,
			StopRepository stops, TripRepository trips, StopTimeRepository stopTimes,
			TransactionOperations transaction, ServiceCalendar calendar) {
		this.source = source;
		this.selector = selector;
		this.routes = routes;
		this.stops = stops;
		this.trips = trips;
		this.stopTimes = stopTimes;
		this.transaction = transaction;
		this.calendar = calendar;
	}

	/** @throws InvalidScheduleException if the timetable cannot be used; nothing is changed then */
	public ImportReport importSchedule() {
		// Everything is read and checked first: a bad file never reaches the database,
		// and the transaction does not stay open during the download.
		SelectedSchedule selected;
		try (Schedule schedule = source.open()) {
			selected = selector.select(schedule);
		}
		ImportReport report = transaction.execute(status -> store(selected));
		// Only after the commit: a failed import leaves the calendar of the last good one.
		calendar.update(selected.dayTypesByDate());
		return report;
	}

	private ImportReport store(SelectedSchedule selected) {
		Map<String, Integer> routeIds = storeRoutes(selected.routes());
		Map<String, Integer> stopIds = storeStops(selected.stops());
		Map<String, Integer> tripIds = storeTrips(selected, routeIds);
		List<StopTime> incoming = selected.stopTimes().stream()
				.map(time -> new StopTime(tripIds.get(time.gtfsTripId()), time.stopSequence(),
						stopIds.get(time.gtfsStopId()), time.arrival()))
				.toList();
		TimetableChanges changes = TimetableChanges.between(
				stopTimes.findByTrips(Set.copyOf(tripIds.values())), incoming);
		stopTimes.upsertAll(incoming);
		int deactivated = trips.deactivateAllExcept(tripIds.keySet());

		return new ImportReport(routeIds.size(), tripIds.size(), stopIds.size(), incoming.size(), deactivated,
				selected.missingLines(), gtfsIds(changes.tripsWithChangedTimes(), tripIds),
				gtfsIds(changes.tripsWithMissingStops(), tripIds));
	}

	private Map<String, Integer> storeRoutes(List<Route> selected) {
		Map<String, Integer> ids = new HashMap<>();
		for (Route route : selected) {
			ids.put(route.gtfsRouteId(), routes.upsert(route).id());
		}
		return ids;
	}

	private Map<String, Integer> storeStops(List<Stop> selected) {
		Map<String, Integer> ids = new HashMap<>();
		for (Stop stop : selected) {
			ids.put(stop.gtfsStopId(), stops.upsert(stop).id());
		}
		return ids;
	}

	private Map<String, Integer> storeTrips(SelectedSchedule selected, Map<String, Integer> routeIds) {
		Map<String, Integer> ids = new HashMap<>();
		for (FeedTrip trip : selected.trips()) {
			Trip stored = trips.upsert(new Trip(null, trip.gtfsTripId(), routeIds.get(trip.gtfsRouteId()),
					selected.dayTypes().get(trip.serviceId()), trip.headsign(), true));
			ids.put(trip.gtfsTripId(), stored.id());
		}
		return ids;
	}

	private static List<String> gtfsIds(Collection<Integer> ids, Map<String, Integer> idsByGtfsId) {
		return idsByGtfsId.entrySet().stream()
				.filter(entry -> ids.contains(entry.getValue()))
				.map(Map.Entry::getKey)
				.sorted()
				.toList();
	}
}
