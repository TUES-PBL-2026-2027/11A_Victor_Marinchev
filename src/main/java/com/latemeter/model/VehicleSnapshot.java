package com.latemeter.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Позицията на едно превозно средство в даден момент, преведена от данните на ЦГМ.
 * Без координати: пазим само курса и спирката, до която е стигнало.
 *
 * @param tripId       идентификаторът на курса в GTFS (trips.gtfs_trip_id)
 * @param stopSequence поредният номер на текущата спирка в курса
 * @param timestamp    кога е измерена позицията
 */
public record VehicleSnapshot(String tripId, int stopSequence, Instant timestamp) {

	public VehicleSnapshot {
		Objects.requireNonNull(tripId, "tripId");
		Objects.requireNonNull(timestamp, "timestamp");
	}
}
