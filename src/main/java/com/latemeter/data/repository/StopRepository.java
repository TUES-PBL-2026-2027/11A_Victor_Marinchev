package com.latemeter.data.repository;

import java.util.List;
import java.util.Set;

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

	/** Ordered by id; unknown ids are left out. */
	List<Stop> findByIds(Set<Integer> ids);

	/**
	 * Stops of active trips whose code is the query or whose name contains it, case ignored.
	 * A matching code comes first, then by name (code point order) and id.
	 */
	List<Stop> searchActive(String query, int limit);
}
