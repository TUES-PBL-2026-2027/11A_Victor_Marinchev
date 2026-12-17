package com.latemeter.data.feed;

import com.latemeter.model.ServiceTime;

/** A stop time before the import, when the trip and the stop have only GTFS ids. */
public record FeedStopTime(String gtfsTripId, int stopSequence, String gtfsStopId, ServiceTime arrival) {
}
