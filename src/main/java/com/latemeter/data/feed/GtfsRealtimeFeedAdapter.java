package com.latemeter.data.feed;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

import com.google.transit.realtime.GtfsRealtime.FeedEntity;
import com.google.transit.realtime.GtfsRealtime.FeedMessage;
import com.google.transit.realtime.GtfsRealtime.TripDescriptor;
import com.google.transit.realtime.GtfsRealtime.VehiclePosition;
import com.latemeter.model.VehicleSnapshot;

/** The Adapter: turns the protobuf classes of GTFS Realtime into our model. */
public final class GtfsRealtimeFeedAdapter implements RealtimeFeed {

	private final GtfsRealtimeClient client;

	public GtfsRealtimeFeedAdapter(GtfsRealtimeClient client) {
		this.client = client;
	}

	@Override
	public List<VehicleSnapshot> fetch() {
		FeedMessage message;
		try {
			message = client.download();
		}
		catch (IOException e) {
			throw new RealtimeFeedException("Cannot read the vehicle positions", e);
		}
		return message.getEntityList().stream()
				.filter(FeedEntity::hasVehicle)
				.map(FeedEntity::getVehicle)
				.filter(GtfsRealtimeFeedAdapter::isComplete)
				.map(GtfsRealtimeFeedAdapter::toSnapshot)
				.toList();
	}

	/** All these fields are optional in GTFS Realtime. */
	private static boolean isComplete(VehiclePosition vehicle) {
		return vehicle.getTrip().hasTripId() && vehicle.getTrip().hasRouteId() && vehicle.hasStopId()
				&& vehicle.hasTimestamp();
	}

	private static VehicleSnapshot toSnapshot(VehiclePosition vehicle) {
		TripDescriptor trip = vehicle.getTrip();
		return new VehicleSnapshot(trip.getTripId(), trip.getRouteId(), vehicle.getStopId(), startDate(trip),
				Instant.ofEpochSecond(vehicle.getTimestamp()));
	}

	private static LocalDate startDate(TripDescriptor trip) {
		if (!trip.hasStartDate()) {
			return null;
		}
		try {
			return LocalDate.parse(trip.getStartDate(), DateTimeFormatter.BASIC_ISO_DATE);
		}
		catch (DateTimeParseException e) {
			// Same as a missing date: the detector finds it from the timetable.
			return null;
		}
	}
}
