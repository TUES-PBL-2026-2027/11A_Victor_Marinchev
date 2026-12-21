package com.latemeter.data.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.latemeter.model.ServiceTime;
import com.latemeter.model.VehicleSnapshot;

class SnapshotRecorderTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 22);

	@TempDir
	private Path folder;

	@Test
	void writesOneJsonLinePerDownloadThatReadsBackTheSame() {
		RecordedDownload first = download("10:00:00", vehicle("T1", "S2", "09:59:57", null));
		RecordedDownload second = download("10:00:15",
				vehicle("T1", "S3", "10:00:12", null), vehicle("T2", "S1", "10:00:10", DAY));
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(first);
			recorder.write(second);
		}

		Path file = single(snapshotFiles());
		assertEquals("snapshots-2026-12-22T10-00-00.jsonl.gz", file.getFileName().toString());
		assertEquals(List.of(first, second), Recordings.downloads(file));
		// Readable times, not epoch numbers.
		assertTrue(Recordings.lines(file).lines().get(0).contains("\"downloadedAt\":\"2026-12-22T08:00:00Z\""));
	}

	@Test
	void startsANewFileEveryHour() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download("10:59:50"));
			recorder.write(download("11:00:05"));
			recorder.write(download("11:00:20"));
		}

		List<Path> files = snapshotFiles();
		assertEquals(List.of("snapshots-2026-12-22T10-59-50.jsonl.gz", "snapshots-2026-12-22T11-00-05.jsonl.gz"),
				files.stream().map(file -> file.getFileName().toString()).toList());
		assertEquals(1, Recordings.downloads(files.get(0)).size());
		assertEquals(2, Recordings.downloads(files.get(1)).size());
	}

	@Test
	void aRestartWritesANewFileAndKeepsTheOldOne() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download("10:00:00"));
		}
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download("10:20:00"));
		}

		assertEquals(2, snapshotFiles().size());
	}

	@Test
	void everyLineCanBeReadEvenIfTheFileWasNeverClosed() {
		SnapshotRecorder recorder = new SnapshotRecorder(folder);
		recorder.write(download("10:00:00"));
		recorder.write(download("10:00:15"));
		recorder.write(download("10:00:30"));

		// As after a killed process or an empty battery: no gzip ending yet.
		Recordings.Lines unclosed = Recordings.lines(single(snapshotFiles()));
		assertEquals(3, unclosed.lines().size());
		assertFalse(unclosed.complete());

		recorder.close();
		Recordings.Lines closed = Recordings.lines(single(snapshotFiles()));
		assertEquals(3, closed.lines().size());
		assertTrue(closed.complete());
	}

	@Test
	void aDownloadAfterCloseIsIgnored() {
		SnapshotRecorder recorder = new SnapshotRecorder(folder);
		recorder.close();

		recorder.write(download("10:00:00"));

		assertEquals(List.of(), snapshotFiles());
	}

	private List<Path> snapshotFiles() {
		return Recordings.files(folder, "snapshots-");
	}

	private static Path single(List<Path> files) {
		assertEquals(1, files.size(), files.toString());
		return files.get(0);
	}

	private static RecordedDownload download(String time, VehicleSnapshot... vehicles) {
		return new RecordedDownload(at(time), List.of(vehicles));
	}

	private static VehicleSnapshot vehicle(String tripId, String stopId, String time, LocalDate startDate) {
		return new VehicleSnapshot(tripId, "TM5", stopId, startDate, at(time));
	}

	private static Instant at(String time) {
		return ServiceTime.parse(time).toInstant(DAY);
	}
}
