package com.latemeter.data.repository.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.BatchSpec;
import org.springframework.stereotype.Repository;

import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.model.DayType;
import com.latemeter.model.Route;
import com.latemeter.model.ScheduledVisit;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.StopTime;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;

@Repository
public class JdbcStopTimeRepository implements StopTimeRepository {

	private final JdbcClient jdbc;

	public JdbcStopTimeRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void upsertAll(Collection<StopTime> stopTimes) {
		if (stopTimes.isEmpty()) {
			return;
		}
		// One batch for all times (the import writes tens of thousands): a single
		// PreparedStatement and executeBatch instead of a separate query per row.
		BatchSpec batch = jdbc.sql("""
				INSERT INTO stop_times (trip_id, stop_sequence, stop_id, scheduled_arrival_sec)
				VALUES (:tripId, :stopSequence, :stopId, :scheduledArrivalSec)
				ON CONFLICT (trip_id, stop_sequence) DO UPDATE
				    SET stop_id = EXCLUDED.stop_id,
				        scheduled_arrival_sec = EXCLUDED.scheduled_arrival_sec
				""").batch();
		for (StopTime st : stopTimes) {
			batch.entry(e -> e
					.param("tripId", st.tripId())
					.param("stopSequence", st.stopSequence())
					.param("stopId", st.stopId())
					.param("scheduledArrivalSec", st.scheduledArrival().secondsOfDay()));
		}
		batch.update();
	}

	@Override
	public Optional<StopTime> find(int tripId, int stopSequence) {
		return jdbc.sql("""
				SELECT trip_id, stop_sequence, stop_id, scheduled_arrival_sec
				FROM stop_times
				WHERE trip_id = :tripId AND stop_sequence = :stopSequence
				""")
				.param("tripId", tripId)
				.param("stopSequence", stopSequence)
				.query(JdbcStopTimeRepository::mapStopTime)
				.optional();
	}

	@Override
	public List<StopTime> findByTrips(Set<Integer> tripIds) {
		return jdbc.sql("""
				SELECT trip_id, stop_sequence, stop_id, scheduled_arrival_sec
				FROM stop_times
				WHERE trip_id = ANY(?)
				ORDER BY trip_id, stop_sequence
				""")
				.param(tripIds.toArray(Integer[]::new))
				.query(JdbcStopTimeRepository::mapStopTime)
				.list();
	}

	@Override
	public List<ScheduledVisit> findActiveByStop(int stopId, DayType dayType) {
		return jdbc.sql("""
				SELECT st.trip_id, st.stop_sequence, st.stop_id, st.scheduled_arrival_sec,
				       t.id, t.gtfs_trip_id, t.route_id, t.day_type, t.headsign, t.active,
				       r.gtfs_route_id, r.short_name, r.vehicle_type
				FROM stop_times st
				JOIN trips t ON t.id = st.trip_id
				JOIN routes r ON r.id = t.route_id
				WHERE st.stop_id = :stopId AND t.active AND t.day_type = :dayType
				ORDER BY st.scheduled_arrival_sec, st.trip_id, st.stop_sequence
				""")
				.param("stopId", stopId)
				.param("dayType", dayType.name())
				.query((rs, rowNum) -> {
					Trip trip = JdbcTripRepository.mapTrip(rs, rowNum);
					Route route = new Route(trip.routeId(), rs.getString("gtfs_route_id"), rs.getString("short_name"),
							VehicleType.valueOf(rs.getString("vehicle_type")));
					return new ScheduledVisit(route, trip, mapStopTime(rs, rowNum));
				})
				.list();
	}

	private static StopTime mapStopTime(ResultSet rs, int rowNum) throws SQLException {
		return new StopTime(rs.getInt("trip_id"), rs.getInt("stop_sequence"), rs.getInt("stop_id"),
				new ServiceTime(rs.getInt("scheduled_arrival_sec")));
	}
}
