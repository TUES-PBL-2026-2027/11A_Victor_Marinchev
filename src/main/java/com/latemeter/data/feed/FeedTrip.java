package com.latemeter.data.feed;

/**
 * A trip before the import: it has only GTFS ids, and its day type is not known yet.
 *
 * @param headsign may be missing
 */
public record FeedTrip(String gtfsTripId, String gtfsRouteId, String serviceId, String headsign) {
}
