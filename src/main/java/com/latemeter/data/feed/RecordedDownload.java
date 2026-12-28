package com.latemeter.data.feed;

import java.time.Instant;
import java.util.List;

import com.latemeter.model.VehicleSnapshot;

/**
 * One download of the real-time feed, as one line of a recording.
 *
 * @param downloadedAt when it was downloaded; the vehicles carry their own timestamps
 * @param vehicles     only the vehicles of the tracked lines
 */
public record RecordedDownload(Instant downloadedAt, List<VehicleSnapshot> vehicles) {

	public RecordedDownload {
		// IllegalArgumentException, not NullPointerException: a line of a file without a field is bad
		// input, which RecordingReader reports with the file and the line.
		if (downloadedAt == null || vehicles == null) {
			throw new IllegalArgumentException("A download needs downloadedAt and vehicles");
		}
		vehicles = List.copyOf(vehicles);
	}
}
