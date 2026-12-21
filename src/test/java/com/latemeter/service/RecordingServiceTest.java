package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.latemeter.data.feed.GtfsZip;
import com.latemeter.data.feed.InvalidScheduleException;
import com.latemeter.data.feed.RecordedDownload;
import com.latemeter.data.feed.Recordings;
import com.latemeter.data.feed.SnapshotRecorder;

class RecordingServiceTest {

	private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
	private static final LocalDate TUESDAY = RecordingFixture.DAY;

	@TempDir
	private Path folder;

	private final List<SnapshotRecorder> recorders = new ArrayList<>();
	private final MutableClock clock = new MutableClock(TUESDAY, "10:00:00");

	@AfterEach
	void closeRecorders() {
		recorders.forEach(SnapshotRecorder::close);
	}

	@Test
	void theFirstRoundSavesTheTimetableAndRecordsOnlyTheTrackedLines() {
		publish();
		RecordingService service = service();

		int written = service.record(List.of(RecordingFixture.bus604(), RecordingFixture.vehicle("1-WEEKDAY", "A1"),
				RecordingFixture.vehicle("6-NIGHT", "TB6")));
		recorders.forEach(SnapshotRecorder::close);

		assertEquals(1, written);
		assertEquals(List.of(new RecordedDownload(clock.instant(), List.of(RecordingFixture.bus604()))),
				Recordings.downloads(single(Recordings.files(recordings(), "snapshots-"))));
		assertEquals(List.of("gtfs-2026-12-22.zip"), names(Recordings.files(recordings(), "gtfs-")));
	}

	@Test
	void beforeFourInTheMorningThePreviousDaysTimetableIsCurrent() {
		publish();
		RecordingService service = service();
		clock.set(TUESDAY, "02:00:00");

		assertEquals(MONDAY, service.saveTimetableIfDue().orElseThrow().publishedOn());
		clock.set(TUESDAY, "03:59:59");
		assertTrue(service.saveTimetableIfDue().isEmpty());
		clock.set(TUESDAY, "04:00:00");
		assertEquals(TUESDAY, service.saveTimetableIfDue().orElseThrow().publishedOn());
	}

	@Test
	void aRestartUsesTheSavedTimetableWithoutDownloadingAgain() {
		publish();
		service().saveTimetableIfDue();
		deletePublished();

		RecordingService restarted = service();
		clock.set(TUESDAY, "15:00:00");

		assertTrue(restarted.saveTimetableIfDue().isEmpty());
		assertEquals(1, restarted.record(List.of(RecordingFixture.bus604())));
	}

	@Test
	void aFailedDownloadIsRetriedAfterFiveMinutesAndTheOldTimetableStaysInUse() {
		publish();
		clock.set(MONDAY, "10:00:00");
		service().saveTimetableIfDue();
		deletePublished();
		RecordingService service = service();
		clock.set(TUESDAY, "05:00:00");

		assertThrows(InvalidScheduleException.class, service::saveTimetableIfDue);
		assertEquals(1, service.record(List.of(RecordingFixture.bus604())));

		publish();
		clock.advance(Duration.ofMinutes(4));
		assertTrue(service.saveTimetableIfDue().isEmpty());
		clock.advance(Duration.ofMinutes(1));
		assertEquals(TUESDAY, service.saveTimetableIfDue().orElseThrow().publishedOn());
	}

	@Test
	void withoutATimetableNothingIsRecordedAndNothingIsThrown() {
		RecordingService service = service();

		assertEquals(0, service.record(List.of(RecordingFixture.bus604())));

		assertFalse(service.hasTimetable());
		assertEquals(List.of(), Recordings.files(recordings(), ""));
	}

	@Test
	void thePublicationDayChangesAtFour() {
		assertEquals(MONDAY, RecordingService.publicationDay(LocalDateTime.of(TUESDAY, LocalTime.of(3, 59))));
		assertEquals(TUESDAY, RecordingService.publicationDay(LocalDateTime.of(TUESDAY, LocalTime.of(4, 0))));
	}

	private RecordingService service() {
		SnapshotRecorder recorder = new SnapshotRecorder(recordings());
		recorders.add(recorder);
		return RecordingFixture.service(published(), recordings(), recorder, clock);
	}

	private void publish() {
		GtfsZip.small().writeTo(published());
	}

	private void deletePublished() {
		try {
			Files.delete(published());
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private Path published() {
		return folder.resolve("published.zip");
	}

	private Path recordings() {
		return folder.resolve("recordings");
	}

	private static Path single(List<Path> files) {
		assertEquals(1, files.size(), files.toString());
		return files.get(0);
	}

	private static List<String> names(List<Path> files) {
		return files.stream().map(file -> file.getFileName().toString()).toList();
	}
}
