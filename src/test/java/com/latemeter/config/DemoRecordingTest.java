package com.latemeter.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.RecordedFeed;
import com.latemeter.data.feed.RecordingFiles;
import com.latemeter.data.feed.RecordingReader;
import com.latemeter.data.repository.inmemory.InMemoryDatabase;
import com.latemeter.data.repository.inmemory.InMemoryRouteRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopTimeRepository;
import com.latemeter.data.repository.inmemory.InMemoryTripRepository;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.VehicleType;
import com.latemeter.service.ImportReport;
import com.latemeter.service.ScheduleImportService;
import com.latemeter.service.ScheduleSelector;
import com.latemeter.service.ServiceCalendar;

/** The recording in the JAR that the demo profile replays: 21 December 12:38 to 28 December 12:30. */
class DemoRecordingTest {

	private static final Path FOLDER = Path.of("src/main/resources/demo");

	private static final long MAX_BYTES = 25L * 1024 * 1024;

	@Test
	void demoDataIsTheWholeRecordingWithOneTimetableAndStaysSmall() throws IOException {
		List<Path> files;
		try (Stream<Path> list = Files.list(FOLDER)) {
			files = list.sorted().toList();
		}
		long bytes = 0;
		for (Path file : files) {
			bytes += Files.size(file);
		}

		assertTrue(bytes <= MAX_BYTES, bytes + " bytes, the agreed limit is about 25 MB");
		// Only the newest timetable is imported; older ones would be dead weight.
		assertEquals(List.of("gtfs-2026-12-28.zip"), names(files, "gtfs-"));
		assertEquals(182, names(files, "snapshots-").size());
		assertEquals(183, files.size(), "nothing else in the folder");
	}

	@Test
	void demoShowsTheRecordedDaysAndItsTodayRunsTheWeekendTimetable() {
		RecordingFiles files = RecordingFiles.at("classpath:demo/");
		RecordedFeed recording = new RecordedFeed(new RecordingReader(), files.snapshots());
		ServiceCalendar calendar = new ServiceCalendar();
		InMemoryDatabase db = new InMemoryDatabase();
		ImportReport report = new ScheduleImportService(new DemoConfig().scheduleSource(files),
				ScheduleSelector.forDays(List.of(new LineKey("604", VehicleType.BUS)), DemoConfig.importWindow(recording)),
				new InMemoryRouteRepository(db), new InMemoryStopRepository(db), new InMemoryTripRepository(db),
				new InMemoryStopTimeRepository(db), TransactionOperations.withoutTransaction(), calendar)
				.importSchedule();

		LocalDate today = LocalDate.now(DemoConfig.clockAt(recording));

		assertEquals("gtfs-2026-12-28.zip", files.timetable().getFilename());
		assertEquals(new DateRange(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 28)), DemoConfig.importWindow(recording));
		assertTrue(report.trips() > 0, "the timetable has the trips of the recorded days");
		// Monday 28 December runs the weekend timetable, so the page opens on weekends.
		assertEquals(LocalDate.of(2026, 12, 28), today);
		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(today));
		// The weekdays of the recording: 21 (from 12:38), 22 and 23 December.
		assertEquals(DayType.WEEKDAY, calendar.dayTypeOf(LocalDate.of(2026, 12, 23)));
		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(LocalDate.of(2026, 12, 24)));
	}

	private static List<String> names(List<Path> files, String prefix) {
		return files.stream().map(file -> file.getFileName().toString()).filter(name -> name.startsWith(prefix)).toList();
	}
}
