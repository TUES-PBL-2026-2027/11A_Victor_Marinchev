package com.latemeter.service;

import java.util.List;

import com.latemeter.model.LineKey;

/**
 * What an import did.
 *
 * @param tripsWithChangedTimes GTFS ids of known trips that came with another time
 * @param tripsWithMissingStops GTFS ids of known trips that came without one of their stops
 */
public record ImportReport(int lines, int trips, int stops, int stopTimes, int deactivatedTrips,
		List<LineKey> missingLines, List<String> tripsWithChangedTimes, List<String> tripsWithMissingStops) {
}
