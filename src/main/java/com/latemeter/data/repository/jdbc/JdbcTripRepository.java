package com.latemeter.data.repository.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Trip;

@Repository
public class JdbcTripRepository implements TripRepository {

	private final JdbcClient jdbc;

	public JdbcTripRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Trip upsert(Trip trip) {
		Integer id = jdbc.sql("""
				INSERT INTO trips (gtfs_trip_id, route_id, day_type, headsign, active)
				VALUES (:gtfsTripId, :routeId, :dayType, :headsign, :active)
				ON CONFLICT (gtfs_trip_id) DO UPDATE
				    SET route_id = EXCLUDED.route_id,
				        day_type = EXCLUDED.day_type,
				        headsign = EXCLUDED.headsign,
				        active = EXCLUDED.active
				RETURNING id
				""")
				.param("gtfsTripId", trip.gtfsTripId())
				.param("routeId", trip.routeId())
				.param("dayType", trip.dayType().name())
				.param("headsign", trip.headsign())
				.param("active", trip.active())
				.query(Integer.class)
				.single();
		return new Trip(id, trip.gtfsTripId(), trip.routeId(), trip.dayType(), trip.headsign(), trip.active());
	}

	@Override
	public int deactivateAllExcept(Set<String> gtfsTripIds) {
		// An array instead of NOT IN (...): one parameter, however many trips there are.
		return jdbc.sql("""
				UPDATE trips
				SET active = false
				WHERE active AND gtfs_trip_id <> ALL(?)
				""")
				.param(gtfsTripIds.toArray(String[]::new))
				.update();
	}

	@Override
	public Optional<Trip> findByGtfsTripId(String gtfsTripId) {
		return jdbc.sql("""
				SELECT id, gtfs_trip_id, route_id, day_type, headsign, active
				FROM trips
				WHERE gtfs_trip_id = :gtfsTripId
				""")
				.param("gtfsTripId", gtfsTripId)
				.query(JdbcTripRepository::mapTrip)
				.optional();
	}

	@Override
	public List<Trip> findByIds(Set<Integer> ids) {
		return jdbc.sql("""
				SELECT id, gtfs_trip_id, route_id, day_type, headsign, active
				FROM trips
				WHERE id = ANY(?)
				ORDER BY id
				""")
				.param(ids.toArray(Integer[]::new))
				.query(JdbcTripRepository::mapTrip)
				.list();
	}

	@Override
	public List<Trip> findActiveByLine(LineKey line, DayType dayType) {
		return jdbc.sql("""
				SELECT t.id, t.gtfs_trip_id, t.route_id, t.day_type, t.headsign, t.active
				FROM trips t
				JOIN routes r ON r.id = t.route_id
				WHERE r.short_name = :number AND r.vehicle_type = :vehicleType
				  AND t.active AND t.day_type = :dayType
				ORDER BY t.id
				""")
				.param("number", line.number())
				.param("vehicleType", line.type().name())
				.param("dayType", dayType.name())
				.query(JdbcTripRepository::mapTrip)
				.list();
	}

	static Trip mapTrip(ResultSet rs, int rowNum) throws SQLException {
		return new Trip(rs.getInt("id"), rs.getString("gtfs_trip_id"), rs.getInt("route_id"),
				DayType.valueOf(rs.getString("day_type")), rs.getString("headsign"), rs.getBoolean("active"));
	}
}
