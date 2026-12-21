package com.latemeter.service;

import java.util.List;

import com.latemeter.model.Stop;

/**
 * One direction of a line, drawn along its most frequent route variant.
 *
 * @param trips    how many active trips run exactly this variant
 * @param stops    the stops of the variant in order
 * @param segments one per pair of neighbouring stops, in the same order
 */
public record RouteDirection(int trips, List<Stop> stops, List<SegmentDelay> segments) {

	public RouteDirection {
		stops = List.copyOf(stops);
		segments = List.copyOf(segments);
		if (segments.size() != stops.size() - 1) {
			throw new IllegalArgumentException(
					"A route of " + stops.size() + " stops has " + (stops.size() - 1) + " segments, not " + segments.size());
		}
	}
}
