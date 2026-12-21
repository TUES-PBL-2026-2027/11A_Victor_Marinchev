package com.latemeter.data.feed;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;

import com.latemeter.model.LineKey;
import com.latemeter.model.VehicleType;

class TimetableArchiveTest {

	private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
	private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 22);
	private static final List<LineKey> BUS_604 = List.of(new LineKey("604", VehicleType.BUS));

	@TempDir
	private Path folder;

	@Test
	void savesTheReducedTimetableUnderItsDay() {
		Path recordings = folder.resolve("recordings");
		TimetableArchive archive = archive(GtfsZip.small().writeTo(folder.resolve("published.zip")), recordings);

		ArchivedTimetable saved = archive.save(TUESDAY);

		assertEquals(new ArchivedTimetable(TUESDAY, recordings.resolve("gtfs-2026-12-22.zip"), Set.of("A91")), saved);
		// No temporary files are left behind.
		assertEquals(List.of(saved.file()), Recordings.files(recordings, ""));
	}

	@Test
	void theNewestIsTheLatestDayAndOtherFilesAreIgnored() throws IOException {
		TimetableArchive archive = archive(GtfsZip.small().writeTo(folder.resolve("published.zip")), folder);
		archive.save(TUESDAY);
		archive.save(MONDAY);
		Files.writeString(folder.resolve("gtfs-old.zip"), "not a timetable");

		assertEquals(new ArchivedTimetable(TUESDAY, folder.resolve("gtfs-2026-12-22.zip"), Set.of("A91")),
				archive.newest().orElseThrow());
	}

	@Test
	void thereIsNoNewestBeforeTheFirstSave() {
		TimetableArchive archive = archive(folder.resolve("published.zip"), folder.resolve("recordings"));

		assertTrue(archive.newest().isEmpty());
	}

	@Test
	void aFailedDownloadLeavesTheSavedTimetableAsItWas() throws IOException {
		Path published = GtfsZip.small().writeTo(folder.resolve("published.zip"));
		Path recordings = folder.resolve("recordings");
		TimetableArchive archive = archive(published, recordings);
		Path saved = archive.save(TUESDAY).file();
		byte[] before = Files.readAllBytes(saved);
		Files.delete(published);

		assertThrows(InvalidScheduleException.class, () -> archive.save(TUESDAY));

		assertArrayEquals(before, Files.readAllBytes(saved));
		assertEquals(List.of(saved), Recordings.files(recordings, ""));
	}

	@Test
	void aTimetableWithoutTrackedLinesIsNotSaved() {
		Path recordings = folder.resolve("recordings");
		TimetableArchive archive = new TimetableArchive(
				new GtfsZipScheduleSource(new FileSystemResource(GtfsZip.small().writeTo(folder.resolve("p.zip")))),
				new GtfsZipReducer(List.of(new LineKey("20", VehicleType.TRAM))), recordings);

		assertThrows(InvalidScheduleException.class, () -> archive.save(TUESDAY));

		assertEquals(List.of(), Recordings.files(recordings, ""));
	}

	private static TimetableArchive archive(Path published, Path recordings) {
		return new TimetableArchive(new GtfsZipScheduleSource(new FileSystemResource(published)),
				new GtfsZipReducer(BUS_604), recordings);
	}
}
