package com.latemeter.data.repository;

import com.latemeter.model.Route;

public interface RouteRepository {

	/**
	 * Updates the existing line if its GTFS id is already stored.
	 *
	 * @return the line with its internal key
	 */
	Route upsert(Route route);
}
