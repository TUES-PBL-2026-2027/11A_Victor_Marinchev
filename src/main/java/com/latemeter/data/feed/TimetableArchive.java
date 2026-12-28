package com.latemeter.data.feed;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reduced timetables in a folder, one per day of publication: gtfs-2026-12-22.zip. */
public final class TimetableArchive {

	private static final Logger log = LoggerFactory.getLogger(TimetableArchive.class);

	private static final Pattern FILE_NAME = Pattern.compile("gtfs-(\\d{4}-\\d{2}-\\d{2})\\.zip");

	private final GtfsZipScheduleSource source;
	private final GtfsZipReducer reducer;
	private final Path directory;

	public TimetableArchive(GtfsZipScheduleSource source, GtfsZipReducer reducer, Path directory) {
		this.source = source;
		this.reducer = reducer;
		this.directory = directory;
	}

	/** @return the timetable with the latest date in its name, e.g. after a restart without internet */
	public Optional<ArchivedTimetable> newest() {
		if (!Files.isDirectory(directory)) {
			return Optional.empty();
		}
		try (Stream<Path> files = Files.list(directory)) {
			return files.filter(file -> FILE_NAME.matcher(file.getFileName().toString()).matches())
					.max(Comparator.comparing(file -> file.getFileName().toString()))
					.map(file -> new ArchivedTimetable(dateOf(file), file, reducer.trackedRouteIds(file)));
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot list " + directory, e);
		}
	}

	/**
	 * Downloads the timetable and saves the tracked lines; an older file of the same day is replaced.
	 *
	 * @throws InvalidScheduleException if the download fails or has none of the tracked lines;
	 *                                  the folder then stays as it was
	 */
	public ArchivedTimetable save(LocalDate publishedOn) {
		Path target = directory.resolve("gtfs-" + publishedOn + ".zip");
		Path download = null;
		Path reduced = null;
		try {
			Files.createDirectories(directory);
			download = Files.createTempFile(directory, "gtfs-download-", ".tmp");
			reduced = Files.createTempFile(directory, "gtfs-reduced-", ".tmp");
			source.downloadTo(download);
			Set<String> routeIds = reducer.reduce(download, reduced);
			if (routeIds.isEmpty()) {
				throw new InvalidScheduleException("The timetable has none of the tracked lines");
			}
			Files.move(reduced, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			return new ArchivedTimetable(publishedOn, target, routeIds);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot save the timetable in " + directory, e);
		}
		finally {
			deleteQuietly(download);
			deleteQuietly(reduced);
		}
	}

	private static LocalDate dateOf(Path file) {
		Matcher matcher = FILE_NAME.matcher(file.getFileName().toString());
		matcher.matches();
		return LocalDate.parse(matcher.group(1));
	}

	private static void deleteQuietly(Path file) {
		if (file == null) {
			return;
		}
		try {
			Files.deleteIfExists(file);
		}
		catch (IOException e) {
			// Logged, not thrown: a leftover .tmp file is harmless, and from the finally block of
			// save() an exception here would hide the error that matters.
			log.warn("Cannot delete the temporary file {}: {}", file, e.toString());
		}
	}
}
