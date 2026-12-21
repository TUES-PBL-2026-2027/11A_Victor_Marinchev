package com.latemeter.service;

import static com.latemeter.service.CollectionFixture.heading;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.GtfsZip;
import com.latemeter.data.feed.RecordedDownload;
import com.latemeter.data.feed.RecordedFeed;
import com.latemeter.data.feed.RecordingFiles;
import com.latemeter.data.feed.RecordingReader;
import com.latemeter.data.feed.SnapshotRecorder;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.VehicleSnapshot;
import com.latemeter.service.DemoReplayService.ReplayReport;

class DemoReplayServiceTest {

	@TempDir
	private Path folder;

	private final CollectionFixture fixture = new CollectionFixture()
			.addTrip("T1", "A 08:00:00", "B 08:05:00", "C 08:10:00", "D 08:15:00");

	@BeforeEach
	void record() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			write(recorder, heading("T1", "B", "08:06:00"), heading("T9", "X", "08:06:00"));
			write(recorder, heading("T1", "C", "08:06:15"));
			write(recorder, heading("T1", "C", "08:11:00"));
			write(recorder, heading("T1", "D", "08:11:45"));
		}
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-17.zip"));
	}

	@Test
	void theWholeRecordingGoesThroughTheRealCollection() {
		ReplayReport report = replay(fixture.detector);

		// B and C reached; T9 is on a tracked line but not in the timetable.
		assertEquals(new ReplayReport(4, 5, 2, 0, 1), report);
		assertEquals(List.of(20, 30), fixture.stored().stream().map(ArrivalObservation::stopSequence).toList());
		assertEquals(CollectionFixture.at("08:11:45"), fixture.stored().get(1).actualArrival());
	}

	@Test
	void aSecondStartOfTheDemoStoresNothingNew() {
		replay(fixture.detector);
		List<ArrivalObservation> before = fixture.stored();

		ReplayReport again = replay(fixture.restartedDetector());

		assertEquals(new ReplayReport(4, 5, 0, 2, 1), again);
		assertEquals(before, fixture.stored());
	}

	@Test
	void oneTransactionPerHourOfDownloads() {
		Path longer = folder.resolve("longer");
		try (SnapshotRecorder recorder = new SnapshotRecorder(longer)) {
			for (int i = 0; i <= DemoReplayService.DOWNLOADS_PER_TRANSACTION; i++) {
				recorder.write(new RecordedDownload(CollectionFixture.at("08:00:00").plusSeconds(i), List.of()));
			}
		}
		GtfsZip.small().writeTo(longer.resolve("gtfs-2026-12-17.zip"));
		RecordedFeed recording = new RecordedFeed(new RecordingReader(),
				RecordingFiles.at(longer.toUri().toString()).snapshots());
		AtomicInteger transactions = new AtomicInteger();
		TransactionOperations counting = new TransactionOperations() {
			@Override
			public <T> T execute(TransactionCallback<T> action) {
				transactions.incrementAndGet();
				return action.doInTransaction(new SimpleTransactionStatus());
			}
		};

		ReplayReport report = new DemoReplayService(recording,
				new ArrivalCollector(recording, fixture.detector, fixture.observations), counting).replay();

		assertEquals(DemoReplayService.DOWNLOADS_PER_TRANSACTION + 1, report.downloads());
		assertEquals(2, transactions.get());
	}

	private ReplayReport replay(ArrivalDetector detector) {
		RecordedFeed recording = new RecordedFeed(new RecordingReader(),
				RecordingFiles.at(folder.toUri().toString()).snapshots());
		return new DemoReplayService(recording, new ArrivalCollector(recording, detector, fixture.observations),
				TransactionOperations.withoutTransaction()).replay();
	}

	private static void write(SnapshotRecorder recorder, VehicleSnapshot... vehicles) {
		recorder.write(new RecordedDownload(vehicles[0].timestamp().plusSeconds(2), List.of(vehicles)));
	}
}
