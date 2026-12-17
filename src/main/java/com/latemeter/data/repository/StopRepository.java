package com.latemeter.data.repository;

import java.util.List;

import com.latemeter.model.Stop;

public interface StopRepository {

	/**
	 * Updates the existing stop if its GTFS id is already stored.
	 *
	 * @return the stop with its internal key
	 */
	Stop upsert(Stop stop);

	/** A list, because the code shown at the stop is not unique in the schema. */
	List<Stop> findByCode(String code);
}
