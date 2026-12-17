package com.latemeter.data.feed;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.latemeter.model.Route;
import com.latemeter.model.Stop;

/**
 * One edition of the timetable. The methods take the ids the caller needs, because
 * the whole network is many times larger than the tracked lines.
 * All of them throw {@link InvalidScheduleException} if the data cannot be read.
 */
public interface Schedule extends AutoCloseable {

	/** Without the lines whose vehicle type the project does not support. */
	List<Route> routes();

	List<FeedTrip> trips(Set<String> gtfsRouteIds);

	/** The dates on which each service runs; a service without dates is left out. */
	Map<String, Set<LocalDate>> serviceDates(Set<String> serviceIds);

	List<FeedStopTime> stopTimes(Set<String> gtfsTripIds);

	List<Stop> stops(Set<String> gtfsStopIds);

	@Override
	void close();
}
