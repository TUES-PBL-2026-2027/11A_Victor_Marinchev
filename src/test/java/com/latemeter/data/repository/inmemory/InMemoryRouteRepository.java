package com.latemeter.data.repository.inmemory;

import com.latemeter.data.repository.RouteRepository;
import com.latemeter.model.Route;

public final class InMemoryRouteRepository implements RouteRepository {

	private final InMemoryDatabase db;

	public InMemoryRouteRepository(InMemoryDatabase db) {
		this.db = db;
	}

	@Override
	public Route upsert(Route route) {
		int id = db.routes.values().stream()
				.filter(r -> r.gtfsRouteId().equals(route.gtfsRouteId()))
				.map(Route::id)
				.findFirst()
				.orElseGet(db::nextRouteId);
		Route saved = new Route(id, route.gtfsRouteId(), route.shortName(), route.vehicleType());
		db.routes.put(id, saved);
		return saved;
	}
}
