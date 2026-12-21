package com.latemeter.service;

import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.latemeter.data.feed.ArchivedTimetable;
import com.latemeter.data.feed.InvalidScheduleException;
import com.latemeter.data.feed.RecordedDownload;
import com.latemeter.data.feed.SnapshotRecorder;
import com.latemeter.data.feed.TimetableArchive;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.VehicleSnapshot;

/**
 * Records the vehicle positions of the tracked lines for the demo, together with the
 * timetable they belong to. The recording may stop and start again at any time.
 */
public class RecordingService {

	private static final Logger log = LoggerFactory.getLogger(RecordingService.class);

	/** ЦГМ publishes the day's timetable at about 03:30; before 04:00 the previous one is current. */
	static final LocalTime PUBLISHED_BY = LocalTime.of(4, 0);

	/** A failed download of the timetable is not repeated every round. */
	static final Duration RETRY_AFTER = Duration.ofMinutes(5);

	private final TimetableArchive timetables;
	private final SnapshotRecorder recorder;
	private final Clock clock;

	private ArchivedTimetable timetable;
	private boolean archiveRead;
	private Instant lastAttempt;

	public RecordingService(TimetableArchive timetables, SnapshotRecorder recorder, Clock clock) {
		this.timetables = timetables;
		this.recorder = recorder;
		this.clock = clock;
	}

	/**
	 * Writes one download of the whole network, keeping only the tracked lines.
	 *
	 * @return how many vehicle positions were written; 0 while no timetable could be saved yet
	 */
	public int record(List<VehicleSnapshot> network) {
		saveTimetableQuietly();
		if (timetable == null) {
			// Without a timetable it is unknown which vehicles belong to the tracked lines.
			return 0;
		}
		List<VehicleSnapshot> tracked = network.stream()
				.filter(vehicle -> timetable.gtfsRouteIds().contains(vehicle.routeId()))
				.toList();
		recorder.write(new RecordedDownload(clock.instant(), tracked));
		return tracked.size();
	}

	/**
	 * Downloads the timetable if there is none yet or a newer one has been published since.
	 *
	 * @return the newly saved timetable; empty if the saved one is current or the last attempt was recent
	 * @throws InvalidScheduleException if the download fails; the saved timetable stays in use
	 * @throws UncheckedIOException     if the folder cannot be written
	 */
	public Optional<ArchivedTimetable> saveTimetableIfDue() {
		if (!archiveRead) {
			timetable = timetables.newest().orElse(null);
			archiveRead = true;
		}
		Instant now = clock.instant();
		LocalDate publishedOn = publicationDay(LocalDateTime.ofInstant(now, ServiceTime.SOFIA));
		boolean due = timetable == null || timetable.publishedOn().isBefore(publishedOn);
		if (!due || (lastAttempt != null && now.isBefore(lastAttempt.plus(RETRY_AFTER)))) {
			return Optional.empty();
		}
		lastAttempt = now;
		timetable = timetables.save(publishedOn);
		return Optional.of(timetable);
	}

	public boolean hasTimetable() {
		return timetable != null;
	}

	private void saveTimetableQuietly() {
		try {
			saveTimetableIfDue().ifPresent(saved -> log.info("Timetable saved for the demo: {} ({} tracked lines)",
					saved.file(), saved.gtfsRouteIds().size()));
		}
		catch (InvalidScheduleException | UncheckedIOException e) {
			// The recording goes on with the saved timetable, if there is one.
			log.warn("Cannot save the timetable for the demo, trying again in {} minutes: {}: {}",
					RETRY_AFTER.toMinutes(), e.getMessage(), String.valueOf(e.getCause()));
		}
	}

	static LocalDate publicationDay(LocalDateTime time) {
		LocalDate day = time.toLocalDate();
		return time.toLocalTime().isBefore(PUBLISHED_BY) ? day.minusDays(1) : day;
	}
}
