package com.latemeter.data.repository.jdbc;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.latemeter.data.repository.RouteRepository;
import com.latemeter.model.Route;

@Repository
public class JdbcRouteRepository implements RouteRepository {

	private final JdbcClient jdbc;

	public JdbcRouteRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Route upsert(Route route) {
		Integer id = jdbc.sql("""
				INSERT INTO routes (gtfs_route_id, short_name, vehicle_type)
				VALUES (:gtfsRouteId, :shortName, :vehicleType)
				ON CONFLICT (gtfs_route_id) DO UPDATE
				    SET short_name = EXCLUDED.short_name,
				        vehicle_type = EXCLUDED.vehicle_type
				RETURNING id
				""")
				.param("gtfsRouteId", route.gtfsRouteId())
				.param("shortName", route.shortName())
				.param("vehicleType", route.vehicleType().name())
				.query(Integer.class)
				.single();
		return new Route(id, route.gtfsRouteId(), route.shortName(), route.vehicleType());
	}
}
