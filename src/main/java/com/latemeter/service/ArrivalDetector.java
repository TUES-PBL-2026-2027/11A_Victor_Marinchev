package com.latemeter.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.latemeter.data.repository.RouteRepository;
import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.Stop;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleSnapshot;

/**
 * Finds arrivals by comparing each download with the previous one: a vehicle has
 * reached stop N when its next stop changes from N to N+1.
 * Keeps the trips on the road in memory, so it must be called from one thread at a time.
 */
public class ArrivalDetector {

	private final Set<LineKey> trackedLines;
	private final RouteRepository routes;
	private final TripRepository trips;
	private final StopTimeRepository stopTimes;
	private final StopRepository stops;

	private final Map<String, TripProgress> tripsOnTheRoad = new HashMap<>();

	public ArrivalDetector(List<LineKey> trackedLines, RouteRepository routes, TripRepository trips,
			StopTimeRepository stopTimes, StopRepository stops) {
		this.trackedLines = Set.copyOf(trackedLines);
		this.routes = routes;
		this.trips = trips;
		this.stopTimes = stopTimes;
		this.stops = stops;
	}

	public Detection detect(List<VehicleSnapshot> network) {
		Set<String> trackedRoutes = trackedRoutes();
		List<VehicleSnapshot> snapshots = network.stream()
				.filter(snapshot -> trackedRoutes.contains(snapshot.routeId()))
				.toList();
		forgetMissingTrips(network, snapshots);

		List<ArrivalObservation> arrivals = new ArrayList<>();
		Set<String> unknownTrips = new HashSet<>();
		for (VehicleSnapshot snapshot : snapshots) {
			Optional<TripProgress> progress = progressOf(snapshot.tripId());
			if (progress.isEmpty()) {
				unknownTrips.add(snapshot.tripId());
				continue;
			}
			progress.get().headTo(snapshot.stopId(), snapshot.timestamp())
					.map(reached -> observation(reached, snapshot))
					.ifPresent(arrivals::add);
		}
		return new Detection(snapshots.size(), arrivals, unknownTrips);
	}

	/** Read every time, because the import can add lines while the application runs. */
	private Set<String> trackedRoutes() {
		return routes.findAll().stream()
				.filter(route -> trackedLines.contains(route.lineKey()))
				.map(Route::gtfsRouteId)
				.collect(Collectors.toSet());
	}

	/**
	 * A finished trip disappears from the feed, so this also clears the finished ones. A trip
	 * is kept for a while, because some are missing from a single download and then return.
	 */
	private void forgetMissingTrips(List<VehicleSnapshot> network, List<VehicleSnapshot> snapshots) {
		Set<String> present = snapshots.stream().map(VehicleSnapshot::tripId).collect(Collectors.toSet());
		// The newest position is "now": it also works for recorded data, unlike the clock.
		network.stream().map(VehicleSnapshot::timestamp).max(Comparator.naturalOrder())
				.ifPresent(now -> tripsOnTheRoad.entrySet()
						.removeIf(trip -> !present.contains(trip.getKey()) && trip.getValue().isSilentAt(now)));
	}

	private Optional<TripProgress> progressOf(String gtfsTripId) {
		TripProgress known = tripsOnTheRoad.get(gtfsTripId);
		if (known != null) {
			return Optional.of(known);
		}
		Optional<TripProgress> started = trips.findByGtfsTripId(gtfsTripId).filter(Trip::active).map(this::start);
		started.ifPresent(progress -> tripsOnTheRoad.put(gtfsTripId, progress));
		return started;
	}

	private TripProgress start(Trip trip) {
		List<StopTime> times = stopTimes.findByTrips(Set.of(trip.id()));
		Map<Integer, String> gtfsStopIds = stops
				.findByIds(times.stream().map(StopTime::stopId).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Stop::id, Stop::gtfsStopId));
		return new TripProgress(trip.gtfsTripId(), times,
				times.stream().map(time -> gtfsStopIds.get(time.stopId())).toList());
	}

	private static ArrivalObservation observation(StopTime reached, VehicleSnapshot snapshot) {
		LocalDate serviceDate = snapshot.startDate() != null ? snapshot.startDate()
				: reached.scheduledArrival().closestServiceDate(snapshot.timestamp());
		return new ArrivalObservation(null, reached.tripId(), reached.stopSequence(), serviceDate,
				reached.scheduledArrival(), snapshot.timestamp());
	}
}
