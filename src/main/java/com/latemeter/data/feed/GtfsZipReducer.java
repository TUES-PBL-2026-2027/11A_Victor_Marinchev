package com.latemeter.data.feed;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import com.latemeter.model.LineKey;
import com.latemeter.model.Route;

/**
 * Copies from a GTFS ZIP only the rows of the tracked lines that the import reads, so that
 * the timetable kept for the demo is small. Other files (e.g. shapes.txt) are left out.
 */
public final class GtfsZipReducer {

	/** Copied whole: small, and agency.txt names the source of the data. */
	private static final List<String> WHOLE_FILES = List.of("agency.txt", "feed_info.txt");

	/** For the files that no later file is filtered by: only their rows are copied. */
	private static final Consumer<GtfsCsvReader> NO_IDS_NEEDED = row -> {
		// Nothing to remember from a kept row.
	};

	private final Set<LineKey> trackedLines;

	public GtfsZipReducer(Collection<LineKey> trackedLines) {
		this.trackedLines = Set.copyOf(trackedLines);
	}

	/**
	 * @return the GTFS ids of the tracked lines in the copy
	 * @throws InvalidScheduleException if the ZIP cannot be read or a required file is missing
	 */
	public Set<String> reduce(Path source, Path target) {
		Set<String> routeIds = new HashSet<>();
		Set<String> tripIds = new HashSet<>();
		Set<String> serviceIds = new HashSet<>();
		Set<String> stopIds = new HashSet<>();
		try (ZipFile zip = new ZipFile(source.toFile());
				ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
			copy(zip, out, "routes.txt", this::isTracked, row -> routeIds.add(row.required("route_id")));
			copy(zip, out, "trips.txt", row -> routeIds.contains(row.required("route_id")), row -> {
				tripIds.add(row.required("trip_id"));
				serviceIds.add(row.required("service_id"));
			});
			copy(zip, out, "stop_times.txt", row -> tripIds.contains(row.required("trip_id")),
					row -> stopIds.add(row.required("stop_id")));
			copy(zip, out, "stops.txt", row -> stopIds.contains(row.required("stop_id")), NO_IDS_NEEDED);
			copy(zip, out, "calendar_dates.txt", row -> serviceIds.contains(row.required("service_id")),
					NO_IDS_NEEDED);
			// The import refuses calendar.txt; keeping it lets the demo refuse it the same way.
			if (zip.getEntry("calendar.txt") != null) {
				copy(zip, out, "calendar.txt", row -> serviceIds.contains(row.required("service_id")),
						NO_IDS_NEEDED);
			}
			for (String fileName : WHOLE_FILES) {
				if (zip.getEntry(fileName) != null) {
					copy(zip, out, fileName, row -> true, NO_IDS_NEEDED);
				}
			}
		}
		catch (IOException e) {
			throw new InvalidScheduleException("Cannot reduce the GTFS ZIP " + source + ": " + e.getMessage(), e);
		}
		return routeIds;
	}

	/** @return the GTFS ids of the tracked lines in a ZIP, e.g. one written by {@link #reduce} */
	public Set<String> trackedRouteIds(Path zipFile) {
		try (ZipFile zip = new ZipFile(zipFile.toFile());
				GtfsCsvReader rows = new GtfsCsvReader(zip.getInputStream(requiredEntry(zip, "routes.txt")))) {
			Set<String> routeIds = new HashSet<>();
			while (rows.next()) {
				if (isTracked(rows)) {
					routeIds.add(rows.required("route_id"));
				}
			}
			return routeIds;
		}
		catch (IOException | IllegalArgumentException e) {
			throw new InvalidScheduleException("Cannot read routes.txt in " + zipFile + ": " + e.getMessage(), e);
		}
	}

	private boolean isTracked(GtfsCsvReader row) {
		return GtfsZipSchedule.route(row).map(Route::lineKey).filter(trackedLines::contains).isPresent();
	}

	private static void copy(ZipFile zip, ZipOutputStream out, String fileName, Predicate<GtfsCsvReader> keep,
			Consumer<GtfsCsvReader> onKept) throws IOException {
		out.putNextEntry(new ZipEntry(fileName));
		// Not closed: that would close the whole ZIP.
		Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
		try (GtfsCsvReader rows = new GtfsCsvReader(zip.getInputStream(requiredEntry(zip, fileName)))) {
			writeLine(writer, rows.header());
			while (rows.next()) {
				if (keep.test(rows)) {
					onKept.accept(rows);
					writeLine(writer, rows.fields());
				}
			}
		}
		catch (IllegalArgumentException e) {
			throw new InvalidScheduleException("Cannot read " + fileName + ": " + e.getMessage(), e);
		}
		writer.flush();
		out.closeEntry();
	}

	private static ZipEntry requiredEntry(ZipFile zip, String fileName) {
		ZipEntry entry = zip.getEntry(fileName);
		if (entry == null) {
			throw new InvalidScheduleException(fileName + " is missing from the GTFS ZIP");
		}
		return entry;
	}

	private static void writeLine(Writer writer, List<String> fields) throws IOException {
		writer.write(fields.stream().map(GtfsZipReducer::quoted).collect(Collectors.joining(",")));
		writer.write('\n');
	}

	private static String quoted(String field) {
		if (field.contains(",") || field.contains("\"") || field.contains("\n") || field.contains("\r")) {
			return '"' + field.replace("\"", "\"\"") + '"';
		}
		return field;
	}
}
