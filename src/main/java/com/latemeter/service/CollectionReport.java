package com.latemeter.service;

import java.util.Set;

/**
 * What one round of the collection did.
 *
 * @param vehicles      vehicles on the tracked lines
 * @param duplicates    arrivals that were already stored, e.g. before a restart
 * @param unknownTrips  GTFS ids of trips on the tracked lines that are not in the active timetable
 * @param demoPositions vehicle positions written for the demo; 0 when the recording is off
 */
public record CollectionReport(int vehicles, int recorded, int duplicates, Set<String> unknownTrips,
		int demoPositions) {
}
