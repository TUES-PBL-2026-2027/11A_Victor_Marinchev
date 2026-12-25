package com.latemeter.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.GtfsZip;
import com.latemeter.data.feed.RecordedDownload;
import com.latemeter.data.feed.RecordedFeed;
import com.latemeter.data.feed.RecordingFiles;
import com.latemeter.data.feed.RecordingReader;
import com.latemeter.data.feed.SnapshotRecorder;
import com.latemeter.data.repository.inmemory.InMemoryDatabase;
import com.latemeter.data.repository.inmemory.InMemoryRouteRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopRepository;
import com.latemeter.data.repository.inmemory.InMemoryStopTimeRepository;
import com.latemeter.data.repository.inmemory.InMemoryTripRepository;
import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.VehicleType;
import com.latemeter.service.ScheduleImportService;
import com.latemeter.service.ScheduleSelector;
import com.latemeter.service.ServiceCalendar;

class DemoConfigTest {

	@TempDir
	private Path folder;

	@Test
	void todayIsTheLastRecordedDayEvenIfTheRecordingStartedTheEveningBefore() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download(LocalDate.of(2026, 12, 21), "20:00:00"));
			recorder.write(download(LocalDate.of(2026, 12, 21), "23:59:45"));
			recorder.write(download(LocalDate.of(2026, 12, 22), "06:00:00"));
			recorder.write(download(LocalDate.of(2026, 12, 22), "10:00:00"));
		}
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-21.zip"));
		RecordedFeed recording = new RecordedFeed(new RecordingReader(),
				RecordingFiles.at(folder.toUri().toString()).snapshots());

		Clock clock = DemoConfig.clockAt(recording);

		// The default period of the page ends today, so it includes the recorded Tuesday.
		assertEquals(LocalDate.of(2026, 12, 22), LocalDate.now(clock));
		assertEquals(DayType.WEEKDAY, DayType.of(LocalDate.now(clock)));
		// Fixed: "today" does not move while the demo is shown.
		assertEquals(clock.instant(), clock.instant());
	}

	@Test
	void importWindowIsTheRecordedDaysAndTheDayBefore() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download(LocalDate.of(2026, 12, 21), "12:38:30"));
			recorder.write(download(LocalDate.of(2026, 12, 23), "23:00:00"));
		}
		// A recording stopped and started again: a new file, days later.
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download(LocalDate.of(2026, 12, 27), "21:15:00"));
		}
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-27.zip"));
		RecordedFeed recording = new RecordedFeed(new RecordingReader(),
				RecordingFiles.at(folder.toUri().toString()).snapshots());

		// From Sunday 20: a trip seen just after midnight on the 21st may belong to the 20th.
		assertEquals(new DateRange(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 27)),
				DemoConfig.importWindow(recording));
	}

	@Test
	void todayOfTheDemoIsAWeekendWhenTheLastRecordedDayRunsTheWeekendTimetable() {
		try (SnapshotRecorder recorder = new SnapshotRecorder(folder)) {
			recorder.write(download(LocalDate.of(2026, 12, 23), "10:00:00"));
			// Friday 25 December: the test timetable, as the real one, runs its weekend service.
			recorder.write(download(LocalDate.of(2026, 12, 25), "10:00:00"));
		}
		GtfsZip.small().writeTo(folder.resolve("gtfs-2026-12-25.zip"));
		RecordingFiles files = RecordingFiles.at(folder.toUri().toString());
		RecordedFeed recording = new RecordedFeed(new RecordingReader(), files.snapshots());
		ServiceCalendar calendar = new ServiceCalendar();
		InMemoryDatabase db = new InMemoryDatabase();
		new ScheduleImportService(new DemoConfig().scheduleSource(files),
				ScheduleSelector.forDays(List.of(new LineKey("604", VehicleType.BUS)), DemoConfig.importWindow(recording)),
				new InMemoryRouteRepository(db), new InMemoryStopRepository(db), new InMemoryTripRepository(db),
				new InMemoryStopTimeRepository(db), TransactionOperations.withoutTransaction(), calendar)
				.importSchedule();

		LocalDate today = LocalDate.now(DemoConfig.clockAt(recording));

		assertEquals(LocalDate.of(2026, 12, 25), today);
		assertEquals(DayType.WEEKDAY, DayType.of(today));
		assertEquals(DayType.WEEKEND, calendar.dayTypeOf(today));
	}

	private static RecordedDownload download(LocalDate day, String time) {
		Instant moment = ServiceTime.parse(time).toInstant(day);
		return new RecordedDownload(moment, List.of());
	}
}
