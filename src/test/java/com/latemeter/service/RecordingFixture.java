package com.latemeter.service;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.core.io.FileSystemResource;

import com.latemeter.data.feed.GtfsZipReducer;
import com.latemeter.data.feed.GtfsZipScheduleSource;
import com.latemeter.data.feed.SnapshotRecorder;
import com.latemeter.data.feed.TimetableArchive;
import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.VehicleSnapshot;
import com.latemeter.model.VehicleType;

/** A recording of bus 604 from the small test timetable (GtfsZip.small()). */
final class RecordingFixture {

	static final LocalDate DAY = LocalDate.of(2026, 12, 22);

	private RecordingFixture() {
	}

	/** @param published where the timetable is "published"; it may be missing, as without internet */
	static RecordingService service(Path published, Path recordings, SnapshotRecorder recorder, Clock clock) {
		TimetableArchive archive = new TimetableArchive(new GtfsZipScheduleSource(new FileSystemResource(published)),
				new GtfsZipReducer(List.of(new LineKey("604", VehicleType.BUS))), recordings);
		return new RecordingService(archive, recorder, clock);
	}

	static VehicleSnapshot bus604() {
		return vehicle("604-WEEKDAY", "A91");
	}

	static VehicleSnapshot vehicle(String tripId, String routeId) {
		return new VehicleSnapshot(tripId, routeId, "S2", null, ServiceTime.parse("09:59:55").toInstant(DAY));
	}
}
