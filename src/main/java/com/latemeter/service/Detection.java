package com.latemeter.service;

import java.util.List;
import java.util.Set;

import com.latemeter.model.ArrivalObservation;

/**
 * What one download showed.
 *
 * @param vehicles     vehicles on the tracked lines
 * @param unknownTrips GTFS ids of trips on the tracked lines that are not in the active timetable
 */
public record Detection(int vehicles, List<ArrivalObservation> arrivals, Set<String> unknownTrips) {
}
