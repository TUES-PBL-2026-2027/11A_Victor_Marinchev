package com.latemeter.data.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import com.latemeter.model.ServiceTime;
import com.latemeter.model.VehicleSnapshot;

class RecordedFeedTest {

	private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
	private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 22);

	@TempDir
	private Path folder;

	@Test
	void replaysEveryDownloadInTheOrderItWasRecorded() {
		List<RecordedDownload> written = new ArrayList<>();
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			// Three files: a new hour, and then a restart.
			written.add(write(recorder, MONDAY, "10:59:45", "S1"));
			written.add(write(recorder, MONDAY, "11:00:00", "S2"));
		}
		try (SnapshotRecorder restarted = new SnapshotRecorder(folder)) {
			written.add(write(restarted, MONDAY, "11:20:00", "S3"));
		}
		RecordedFeed feed = feed();

		List<List<VehicleSnapshot>> replayed = new ArrayList<>();
		while (feed.hasNext()) {
			replayed.add(feed.fetch());
		}

		assertEquals(written.stream().map(RecordedDownload::vehicles).toList(), replayed);
		assertThrows(RealtimeFeedException.class, feed::fetch);
	}

	@Test
	void aFileThatWasNeverClosedIsReplayedToItsLastLine() {
		SnapshotRecorder killed = new SnapshotRecorder(folder);
		write(killed, MONDAY, "10:00:00", "S1");
		write(killed, MONDAY, "10:00:15", "S2");

		RecordedFeed feed = feed();

		assertEquals("S1", feed.fetch().get(0).stopId());
		assertEquals("S2", feed.fetch().get(0).stopId());
		assertFalse(feed.hasNext());
		killed.close();
	}

	@Test
	void aFileThatWasNeverClosedIsReportedOnceThoughTheDemoReadsItThreeTimes() {
		SnapshotRecorder killed = new SnapshotRecorder(folder);
		write(killed, MONDAY, "10:00:00", "S1");
		Logger logger = (Logger) LoggerFactory.getLogger(RecordingReader.class);
		ListAppender<ILoggingEvent> logged = new ListAppender<>();
		logged.start();
		logger.addAppender(logged);
		try {
			RecordedFeed feed = feed();

			feed.firstDownloadAt();
			feed.lastDownloadAt();
			feed.fetch();

			assertEquals(1, logged.list.stream().filter(event -> event.getLevel() == Level.WARN).count());
			assertTrue(logged.list.get(0).getFormattedMessage().contains("was not closed properly"));
		}
		finally {
			logger.detachAppender(logged);
			killed.close();
		}
	}

	@Test
	void theLastDownloadIsTheDemosNowEvenIfTheRecordingStartedTheEveningBefore() throws IOException {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			write(recorder, MONDAY, "21:00:00", "S1");
			write(recorder, TUESDAY, "09:30:00", "S2");
		}
		// A file from a start that was stopped before its first download.
		Files.write(folder.resolve("snapshots-2026-12-22T23-00-00.jsonl.gz"), new byte[0]);

		assertEquals(at(TUESDAY, "09:30:00"), feed().lastDownloadAt());
	}

	@Test
	void theNewestTimetableIsTheOneForTheDemo() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			write(recorder, MONDAY, "10:00:00", "S1");
		}
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-21.zip"));
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-22.zip"));

		RecordingFiles files = RecordingFiles.at(folder.toUri().toString());

		assertEquals("gtfs-2026-12-22.zip", files.timetable().getFilename());
		assertEquals(1, files.snapshots().size());
	}

	@Test
	void aFolderWithoutARecordingIsRefused() {
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-21.zip"));

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> RecordingFiles.at(folder.toUri().toString()));
		assertTrue(e.getMessage().contains("latemeter.record.enabled"), e.getMessage());
	}

	@ParameterizedTest
	@ValueSource(strings = { "not a download", "null", "{}", "{\"downloadedAt\":\"2026-12-21T08:00:00Z\"}",
			"{\"vehicles\":[]}" })
	void aBrokenLineStopsTheReplayAndNamesTheFile(String brokenLine) throws IOException {
		Path file = folder.resolve("snapshots-2026-12-21T10-00-00.jsonl.gz");
		try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
			out.write(("{\"downloadedAt\":\"2026-12-21T08:00:00Z\",\"vehicles\":[]}\n" + brokenLine + "\n")
					.getBytes(StandardCharsets.UTF_8));
		}

		RealtimeFeedException e = assertThrows(RealtimeFeedException.class, () -> feed().hasNext());
		assertTrue(e.getMessage().contains("Line 2 of snapshots-2026-12-21T10-00-00.jsonl.gz"), e.getMessage());
	}

	private RecordedFeed feed() {
		if (Recordings.files(folder, "gtfs-").isEmpty()) {
			GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-21.zip"));
		}
		return new RecordedFeed(new RecordingReader(), RecordingFiles.at(folder.toUri().toString()).snapshots());
	}

	private static RecordedDownload write(SnapshotRecorder recorder, LocalDate day, String time, String stopId) {
		Instant moment = at(day, time);
		RecordedDownload download = new RecordedDownload(moment,
				List.of(new VehicleSnapshot("T1", "TM5", stopId, null, moment.minusSeconds(3))));
		recorder.write(download);
		return download;
	}

	private static Instant at(LocalDate day, String time) {
		return ServiceTime.parse(time).toInstant(day);
	}
}
