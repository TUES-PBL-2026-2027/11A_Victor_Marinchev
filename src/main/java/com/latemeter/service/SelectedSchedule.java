package com.latemeter.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.latemeter.data.feed.FeedStopTime;
import com.latemeter.data.feed.FeedTrip;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Route;
import com.latemeter.model.Stop;

/**
 * The part of the timetable that the project imports.
 *
 * @param dayTypes       the day type of each service, by GTFS service id
 * @param dayTypesByDate the day types of the imported services on each date they run
 * @param missingLines   tracked lines without a single trip to import
 */
public record SelectedSchedule(List<Route> routes, List<Stop> stops, List<FeedTrip> trips,
		Map<String, DayType> dayTypes, Map<LocalDate, Set<DayType>> dayTypesByDate, List<FeedStopTime> stopTimes,
		List<LineKey> missingLines) {
}
