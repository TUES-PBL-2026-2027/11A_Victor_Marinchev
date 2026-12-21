package com.latemeter.data.feed;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/**
 * A reduced timetable saved for the demo.
 *
 * @param publishedOn  the day ЦГМ published it
 * @param gtfsRouteIds the tracked lines in it
 */
public record ArchivedTimetable(LocalDate publishedOn, Path file, Set<String> gtfsRouteIds) {

	public ArchivedTimetable {
		Objects.requireNonNull(publishedOn, "publishedOn");
		Objects.requireNonNull(file, "file");
		gtfsRouteIds = Set.copyOf(gtfsRouteIds);
	}
}
