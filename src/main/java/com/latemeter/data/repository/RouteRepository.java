package com.latemeter.data.repository;

import java.util.List;

import com.latemeter.model.Route;

public interface RouteRepository {

	/**
	 * Updates the existing line if its GTFS id is already stored.
	 *
	 * @return the line with its internal key
	 */
	Route upsert(Route route);

	/** Also the lines that are no longer tracked but have old observations. */
	List<Route> findAll();
}
