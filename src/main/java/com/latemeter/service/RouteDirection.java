package com.latemeter.service;

import java.util.List;

import com.latemeter.model.Stop;

/**
 * One direction of a line, drawn along its most frequent route variant.
 *
 * @param trips    how many active trips run exactly this variant
 * @param stops    the stops of the variant in order
 * @param segments in the same order, from the first stop to the last one: one per pair of
 *                 neighbouring stops, or one across a stop that is never measured
 */
public record RouteDirection(int trips, List<Stop> stops, List<SegmentDelay> segments) {

	public RouteDirection {
		stops = List.copyOf(stops);
		segments = List.copyOf(segments);
		int at = 0;
		for (SegmentDelay segment : segments) {
			int end = at + segment.length();
			boolean follows = end < stops.size() && segment.from().equals(stops.get(at)) && segment.to().equals(stops.get(end))
					&& (segment.via() == null || segment.via().equals(stops.get(at + 1)));
			if (!follows) {
				throw new IllegalArgumentException("Segment " + segment.from().name() + " → " + segment.to().name()
						+ " does not follow the route at stop " + (at + 1));
			}
			at = end;
		}
		if (at != Math.max(0, stops.size() - 1)) {
			throw new IllegalArgumentException("The segments end at stop " + (at + 1) + " of " + stops.size());
		}
	}
}
