package com.latemeter.service;

import java.util.List;

import com.latemeter.model.Stop;

/**
 * One direction of a line without its delays: its most frequent route variant, as on the heat
 * map. The page uses it to choose a stop along the route.
 *
 * @param trips how many active trips run exactly this variant
 * @param stops the stops of the variant in order
 */
public record LineRoute(int trips, List<Stop> stops) {

	public LineRoute {
		stops = List.copyOf(stops);
	}
}
