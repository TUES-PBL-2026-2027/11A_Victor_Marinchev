package com.latemeter.data.feed;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.latemeter.model.VehicleSnapshot;

/**
 * One download of the real-time feed, as one line of a recording.
 *
 * @param downloadedAt when it was downloaded; the vehicles carry their own timestamps
 * @param vehicles     only the vehicles of the tracked lines
 */
public record RecordedDownload(Instant downloadedAt, List<VehicleSnapshot> vehicles) {

	public RecordedDownload {
		Objects.requireNonNull(downloadedAt, "downloadedAt");
		vehicles = List.copyOf(vehicles);
	}
}
