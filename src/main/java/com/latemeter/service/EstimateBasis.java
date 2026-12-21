package com.latemeter.service;

/**
 * What a row of the realistic timetable is estimated from.
 * A trip here is the line at the stop at one scheduled clock time on one day type, not a
 * GTFS trip_id: ЦГМ gives a trip a new trip_id with every new timetable.
 */
public enum EstimateBasis {
	/** The same trip on at least 3 days, one arrival per day. */
	TRIP,
	/** Too few days of the trip: all arrivals of its line in the same scheduled hour. */
	HOUR
}
