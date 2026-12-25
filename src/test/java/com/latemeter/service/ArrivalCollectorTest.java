package com.latemeter.service;

import static com.latemeter.service.CollectionFixture.heading;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.latemeter.data.feed.GtfsZip;
import com.latemeter.data.feed.RealtimeFeed;
import com.latemeter.data.feed.RealtimeFeedException;
import com.latemeter.data.feed.Recordings;
import com.latemeter.data.feed.SnapshotRecorder;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.VehicleSnapshot;

class ArrivalCollectorTest {

	@TempDir
	private Path folder;

	private final CollectionFixture fixture = new CollectionFixture()
			.addTrip("T1", "A 08:00:00", "B 08:05:00", "C 08:10:00");

	@Test
	void arrivalsAreStored() {
		collect(heading("T1", "B", "08:06:00"));

		CollectionReport report = collect(heading("T1", "C", "08:06:15"));

		assertEquals(new CollectionReport(1, 1, 0, Set.of(), 0), report);
		assertEquals(List.of(20), fixture.stored().stream().map(ArrivalObservation::stopSequence).toList());
	}

	@Test
	void arrivalSeenAgainIsADuplicateAndTheFirstOneIsKept() {
		collect(heading("T1", "B", "08:06:00"));
		collect(heading("T1", "C", "08:06:15"));
		List<ArrivalObservation> before = fixture.stored();

		collect(heading("T1", "B", "08:06:30"));
		CollectionReport report = collect(heading("T1", "C", "08:06:45"));

		assertEquals(new CollectionReport(1, 0, 1, Set.of(), 0), report);
		assertEquals(before, fixture.stored());
	}

	@Test
	void failedDownloadIsReportedAsAServiceExceptionWithTheSameMessageAndCause() {
		IOException timeout = new IOException("timeout");
		ArrivalCollector collector = new ArrivalCollector(() -> {
			throw new RealtimeFeedException("No connection", timeout);
		}, fixture.detector, fixture.observations);

		FeedUnavailableException e = assertThrows(FeedUnavailableException.class, collector::collect);

		assertEquals("No connection", e.getMessage());
		assertSame(timeout, e.getCause());
		assertEquals(List.of(), fixture.stored());
	}

	@Test
	void withRecordingOnOneDownloadServesTheCollectionAndTheRecording() {
		AtomicInteger downloads = new AtomicInteger();
		List<List<VehicleSnapshot>> rounds = List.of(
				List.of(heading("T1", "B", "08:06:00"), RecordingFixture.bus604()),
				List.of(heading("T1", "C", "08:06:15"), RecordingFixture.bus604()));
		RealtimeFeed feed = () -> rounds.get(downloads.getAndIncrement());
		Path recordings = folder.resolve("recordings");
		CollectionReport report;
		try (SnapshotRecorder recorder = new SnapshotRecorder(recordings)) {
			ArrivalCollector collector = new ArrivalCollector(feed, fixture.detector, fixture.observations,
					Optional.of(recordingService(recordings, recorder)));
			collector.collect();
			report = collector.collect();
		}

		assertEquals(2, downloads.get());
		assertEquals(new CollectionReport(1, 1, 0, Set.of(), 1), report);
		assertEquals(1, fixture.stored().size());
		assertEquals(2, Recordings.downloads(Recordings.files(recordings, "snapshots-").get(0)).size());
	}

	@Test
	void aFailedRecordingDoesNotCostTheArrival() throws IOException {
		// The recorder cannot create its folder, because a file is in the way.
		Path blocked = Files.writeString(folder.resolve("blocked"), "");
		try (SnapshotRecorder recorder = new SnapshotRecorder(blocked)) {
			ArrivalCollector collector = new ArrivalCollector(() -> List.of(heading("T1", "C", "08:06:15")),
					fixture.detector, fixture.observations,
					Optional.of(recordingService(folder.resolve("timetables"), recorder)));
			new ArrivalCollector(() -> List.of(heading("T1", "B", "08:06:00")), fixture.detector,
					fixture.observations).collect();

			assertThrows(UncheckedIOException.class, collector::collect);
		}

		assertEquals(1, fixture.stored().size());
	}

	private RecordingService recordingService(Path timetables, SnapshotRecorder recorder) {
		return RecordingFixture.service(GtfsZip.small().writeTo(folder.resolve("published.zip")), timetables,
				recorder, new MutableClock(RecordingFixture.DAY, "10:00:00"));
	}

	private CollectionReport collect(VehicleSnapshot snapshot) {
		return new ArrivalCollector(() -> List.of(snapshot), fixture.detector, fixture.observations).collect();
	}
}
