package com.latemeter.data.repository.inmemory;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.data.repository.inmemory.InMemoryDatabase.ObservationKey;
import com.latemeter.data.repository.inmemory.InMemoryDatabase.StopTimeKey;
import com.latemeter.data.repository.inmemory.InMemoryDatabase.StoredObservation;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;

public final class InMemoryArrivalObservationRepository implements ArrivalObservationRepository {

	private static final Comparator<ArrivalObservation> ORDER = Comparator
			.comparing(ArrivalObservation::serviceDate)
			.thenComparingInt(ArrivalObservation::tripId)
			.thenComparingInt(ArrivalObservation::stopSequence);

	private final InMemoryDatabase db;

	public InMemoryArrivalObservationRepository(InMemoryDatabase db) {
		this.db = db;
	}

	@Override
	public boolean save(ArrivalObservation observation) {
		if (!db.stopTimes.containsKey(new StopTimeKey(observation.tripId(), observation.stopSequence()))) {
			throw InMemoryDatabase.foreignKeyViolation("No stop time for trip " + observation.tripId()
					+ " and stop sequence " + observation.stopSequence());
		}
		ObservationKey key = new ObservationKey(observation.tripId(), observation.stopSequence(),
				observation.serviceDate());
		if (db.observations.containsKey(key)) {
			return false;
		}
		db.observations.put(key, new StoredObservation(db.nextObservationId(), observation.actualArrival()));
		return true;
	}

	@Override
	public List<ArrivalObservation> findByLine(LineKey line, LocalDate from, LocalDate to) {
		return find(from, to, stopTime -> {
			Trip trip = db.trips.get(stopTime.tripId());
			Route route = db.routes.get(trip.routeId());
			return route.lineKey().equals(line);
		});
	}

	@Override
	public List<ArrivalObservation> findByTrips(Set<Integer> tripIds, LocalDate from, LocalDate to) {
		return find(from, to, stopTime -> tripIds.contains(stopTime.tripId()));
	}

	@Override
	public List<ArrivalObservation> findByStop(int stopId, LocalDate from, LocalDate to) {
		return find(from, to, stopTime -> stopTime.stopId() == stopId);
	}

	private List<ArrivalObservation> find(LocalDate from, LocalDate to, Predicate<StopTime> matches) {
		return db.observations.entrySet().stream()
				.filter(e -> !e.getKey().serviceDate().isBefore(from) && !e.getKey().serviceDate().isAfter(to))
				.map(this::withSchedule)
				.filter(pair -> matches.test(pair.stopTime()))
				.map(Joined::observation)
				.sorted(ORDER)
				.toList();
	}

	private record Joined(StopTime stopTime, ArrivalObservation observation) {
	}

	/** Like JOIN stop_times: the scheduled time comes from the stop time, not from the saved observation. */
	private Joined withSchedule(Map.Entry<ObservationKey, StoredObservation> e) {
		ObservationKey key = e.getKey();
		StopTime stopTime = db.stopTimes.get(new StopTimeKey(key.tripId(), key.stopSequence()));
		ArrivalObservation observation = new ArrivalObservation(e.getValue().id(), key.tripId(),
				key.stopSequence(), key.serviceDate(), stopTime.scheduledArrival(), e.getValue().actualArrival());
		return new Joined(stopTime, observation);
	}
}
