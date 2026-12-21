package com.latemeter.data.feed;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * The files written with latemeter.record.enabled, in a folder or on the classpath: the
 * snapshots-*.jsonl.gz files and the gtfs-*.zip timetables.
 *
 * @param snapshots in the order they were written (their names start with the time)
 * @param timetable the newest timetable
 */
public record RecordingFiles(List<Resource> snapshots, Resource timetable) {

	private static final Comparator<Resource> BY_NAME = Comparator.comparing(Resource::getFilename);

	public RecordingFiles {
		snapshots = List.copyOf(snapshots);
		Objects.requireNonNull(timetable, "timetable");
	}

	/**
	 * @param location a folder, e.g. classpath:demo/ or file:recordings/
	 * @throws IllegalArgumentException if there are no snapshots or no timetable there
	 */
	public static RecordingFiles at(String location) {
		String folder = location.endsWith("/") ? location : location + "/";
		List<Resource> snapshots = find(folder + "snapshots-*.jsonl.gz");
		List<Resource> timetables = find(folder + "gtfs-*.zip");
		if (snapshots.isEmpty() || timetables.isEmpty()) {
			throw new IllegalArgumentException("No recording in " + folder + ": it needs snapshots-*.jsonl.gz and "
					+ "gtfs-*.zip files, written with latemeter.record.enabled=true");
		}
		return new RecordingFiles(snapshots, timetables.getLast());
	}

	private static List<Resource> find(String pattern) {
		try {
			return Arrays.stream(new PathMatchingResourcePatternResolver().getResources(pattern)).sorted(BY_NAME)
					.toList();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot list " + pattern, e);
		}
	}
}
