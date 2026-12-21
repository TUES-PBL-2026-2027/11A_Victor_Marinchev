package com.latemeter.data.repository.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.latemeter.data.repository.StopRepository;
import com.latemeter.model.Stop;

@Repository
public class JdbcStopRepository implements StopRepository {

	private final JdbcClient jdbc;

	public JdbcStopRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Stop upsert(Stop stop) {
		Integer id = jdbc.sql("""
				INSERT INTO stops (gtfs_stop_id, code, name, latitude, longitude)
				VALUES (:gtfsStopId, :code, :name, :latitude, :longitude)
				ON CONFLICT (gtfs_stop_id) DO UPDATE
				    SET code = EXCLUDED.code,
				        name = EXCLUDED.name,
				        latitude = EXCLUDED.latitude,
				        longitude = EXCLUDED.longitude
				RETURNING id
				""")
				.param("gtfsStopId", stop.gtfsStopId())
				.param("code", stop.code())
				.param("name", stop.name())
				.param("latitude", stop.latitude())
				.param("longitude", stop.longitude())
				.query(Integer.class)
				.single();
		return new Stop(id, stop.gtfsStopId(), stop.code(), stop.name(), stop.latitude(), stop.longitude());
	}

	@Override
	public List<Stop> findByCode(String code) {
		return jdbc.sql("""
				SELECT id, gtfs_stop_id, code, name, latitude, longitude
				FROM stops
				WHERE code = :code
				ORDER BY id
				""")
				.param("code", code)
				.query(JdbcStopRepository::mapStop)
				.list();
	}

	@Override
	public List<Stop> findByIds(Set<Integer> ids) {
		return jdbc.sql("""
				SELECT id, gtfs_stop_id, code, name, latitude, longitude
				FROM stops
				WHERE id = ANY(?)
				ORDER BY id
				""")
				.param(ids.toArray(Integer[]::new))
				.query(JdbcStopRepository::mapStop)
				.list();
	}

	@Override
	public List<Stop> searchActive(String query, int limit) {
		// strpos instead of LIKE: % and _ in the query are plain characters. COLLATE "C" sorts
		// by code point, as the in-memory version does.
		return jdbc.sql("""
				SELECT s.id, s.gtfs_stop_id, s.code, s.name, s.latitude, s.longitude
				FROM stops s
				WHERE (lower(s.code) = lower(:query) OR strpos(lower(s.name), lower(:query)) > 0)
				  AND EXISTS (SELECT 1
				              FROM stop_times st
				              JOIN trips t ON t.id = st.trip_id
				              WHERE st.stop_id = s.id AND t.active)
				ORDER BY lower(s.code) = lower(:query) IS NOT TRUE, s.name COLLATE "C", s.id
				LIMIT :limit
				""")
				.param("query", query)
				.param("limit", limit)
				.query(JdbcStopRepository::mapStop)
				.list();
	}

	private static Stop mapStop(ResultSet rs, int rowNum) throws SQLException {
		return new Stop(rs.getInt("id"), rs.getString("gtfs_stop_id"), rs.getString("code"), rs.getString("name"),
				rs.getDouble("latitude"), rs.getDouble("longitude"));
	}
}
