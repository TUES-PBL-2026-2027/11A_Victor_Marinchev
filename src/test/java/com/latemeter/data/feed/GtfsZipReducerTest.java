package com.latemeter.data.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.latemeter.model.LineKey;
import com.latemeter.model.VehicleType;

class GtfsZipReducerTest {

	private static final LineKey BUS_604 = new LineKey("604", VehicleType.BUS);
	private static final LineKey TROLLEYBUS_6 = new LineKey("6", VehicleType.TROLLEYBUS);

	@TempDir
	private Path folder;

	private final GtfsZipReducer reducer = new GtfsZipReducer(List.of(BUS_604, TROLLEYBUS_6));

	@Test
	void keepsOnlyTheRowsOfTheTrackedLines() throws IOException {
		Path full = GtfsZip.small()
				.withFile("agency.txt", "agency_id,agency_name\nA,\"Център за градска мобилност, ЕАД\"\n")
				.withFile("shapes.txt", "shape_id,shape_pt_lat,shape_pt_lon,shape_pt_sequence\nSH1,42.7,23.3,1\n")
				.writeTo(folder.resolve("full.zip"));

		Set<String> routeIds = reducer.reduce(full, folder.resolve("reduced.zip"));

		// TB33 is the second, empty trolleybus 6; the ferry has the number 604 but is not a bus.
		assertEquals(Set.of("A91", "TB6", "TB33"), routeIds);
		Map<String, String> files = entries(folder.resolve("reduced.zip"));
		assertEquals(Set.of("routes.txt", "trips.txt", "stop_times.txt", "stops.txt", "calendar_dates.txt",
				"agency.txt"), files.keySet());
		assertFalse(files.get("routes.txt").contains("F1"));
		assertFalse(files.get("trips.txt").contains("1-WEEKDAY"));
		assertFalse(files.get("stop_times.txt").contains("1-WEEKDAY"));
		assertFalse(files.get("stops.txt").contains("S3"));
		// Quoted fields stay quoted, with their commas, quotes and line breaks.
		assertTrue(files.get("routes.txt").contains("\"ПИРОГОВ, бл. 1\nГАРА ИСКЪР\""));
		assertTrue(files.get("agency.txt").contains("\"Център за градска мобилност, ЕАД\""));
	}

	@Test
	void theCopyReadsTheSameAsTheOriginalForTheTrackedLines() throws IOException {
		Path full = GtfsZip.small().writeTo(folder.resolve("full.zip"));
		Path reduced = folder.resolve("reduced.zip");
		reducer.reduce(full, reduced);

		// GtfsZipSchedule deletes its file on close, so it gets copies.
		try (Schedule original = new GtfsZipSchedule(Files.copy(full, folder.resolve("full-copy.zip")));
				Schedule copy = new GtfsZipSchedule(Files.copy(reduced, folder.resolve("reduced-copy.zip")))) {
			Set<String> routeIds = Set.of("A91", "TB6", "TB33");
			assertEquals(original.routes().stream().filter(route -> routeIds.contains(route.gtfsRouteId())).toList(),
					copy.routes());
			assertEquals(original.trips(routeIds), copy.trips(routeIds));
			Set<String> tripIds = copy.trips(routeIds).stream().map(FeedTrip::gtfsTripId).collect(Collectors.toSet());
			Set<String> serviceIds = copy.trips(routeIds).stream().map(FeedTrip::serviceId)
					.collect(Collectors.toSet());
			assertEquals(original.stopTimes(tripIds), copy.stopTimes(tripIds));
			assertEquals(original.serviceDates(serviceIds), copy.serviceDates(serviceIds));
			assertEquals(original.stops(Set.of("S1", "S2")), copy.stops(Set.of("S1", "S2")));
			// Headsigns and stop names with quotes and commas are read back unchanged.
			assertTrue(copy.trips(routeIds).stream().anyMatch(trip -> "Бул. \"Хр. Ботев\", център".equals(trip.headsign())));
		}
	}

	@Test
	void findsTheTrackedLinesInAZip() {
		Path full = GtfsZip.small().writeTo(folder.resolve("full.zip"));

		assertEquals(Set.of("A91", "TB6", "TB33"), reducer.trackedRouteIds(full));
		assertEquals(Set.of(), new GtfsZipReducer(List.of(new LineKey("20", VehicleType.TRAM))).trackedRouteIds(full));
	}

	@Test
	void aMissingRequiredFileStopsTheReduction() {
		Path full = GtfsZip.small().withoutFile("stops.txt").writeTo(folder.resolve("full.zip"));

		InvalidScheduleException e = assertThrows(InvalidScheduleException.class,
				() -> reducer.reduce(full, folder.resolve("reduced.zip")));
		assertTrue(e.getMessage().contains("stops.txt"), e.getMessage());
	}

	private static Map<String, String> entries(Path zip) throws IOException {
		Map<String, String> files = new LinkedHashMap<>();
		try (InputStream file = Files.newInputStream(zip); ZipInputStream in = new ZipInputStream(file)) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
		return files;
	}
}
