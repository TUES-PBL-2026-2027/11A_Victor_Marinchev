package com.latemeter.data.feed;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.latemeter.model.Route;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.Stop;
import com.latemeter.model.VehicleType;

/** A timetable in a temporary GTFS ZIP file, which is deleted on close. */
final class GtfsZipSchedule implements Schedule {

	private static final String SERVICE_ADDED = "1";

	private final Path file;
	private final ZipFile zip;

	GtfsZipSchedule(Path file) throws IOException {
		this.file = file;
		this.zip = new ZipFile(file.toFile());
	}

	@Override
	public List<Route> routes() {
		List<Route> routes = new ArrayList<>();
		forEachRow("routes.txt", row -> route(row).ifPresent(routes::add));
		return routes;
	}

	/** @return empty for a vehicle type the project does not track or a line without a number */
	static Optional<Route> route(GtfsCsvReader row) {
		Optional<VehicleType> type = VehicleType.fromGtfsRouteType(Integer.parseInt(row.required("route_type")));
		String number = row.optional("route_short_name");
		if (type.isEmpty() || number == null) {
			return Optional.empty();
		}
		return Optional.of(new Route(null, row.required("route_id"), number, type.get()));
	}

	@Override
	public List<FeedTrip> trips(Set<String> gtfsRouteIds) {
		List<FeedTrip> trips = new ArrayList<>();
		forEachRow("trips.txt", row -> {
			String routeId = row.required("route_id");
			if (gtfsRouteIds.contains(routeId)) {
				trips.add(new FeedTrip(row.required("trip_id"), routeId, row.required("service_id"),
						row.optional("trip_headsign")));
			}
		});
		return trips;
	}

	@Override
	public Map<String, Set<LocalDate>> serviceDates(Set<String> serviceIds) {
		// The Sofia feed lists every date in calendar_dates.txt. If it starts to use
		// calendar.txt, reading only the dates would silently drop trips.
		if (zip.getEntry("calendar.txt") != null) {
			throw new InvalidScheduleException("calendar.txt is not supported, only calendar_dates.txt");
		}
		Map<String, Set<LocalDate>> dates = new HashMap<>();
		forEachRow("calendar_dates.txt", row -> {
			String serviceId = row.required("service_id");
			if (serviceIds.contains(serviceId) && SERVICE_ADDED.equals(row.required("exception_type"))) {
				dates.computeIfAbsent(serviceId, id -> new HashSet<>())
						.add(LocalDate.parse(row.required("date"), DateTimeFormatter.BASIC_ISO_DATE));
			}
		});
		return dates;
	}

	@Override
	public List<FeedStopTime> stopTimes(Set<String> gtfsTripIds) {
		List<FeedStopTime> stopTimes = new ArrayList<>();
		forEachRow("stop_times.txt", row -> {
			String tripId = row.required("trip_id");
			if (gtfsTripIds.contains(tripId)) {
				stopTimes.add(new FeedStopTime(tripId, Integer.parseInt(row.required("stop_sequence")),
						row.required("stop_id"), ServiceTime.parse(row.required("arrival_time"))));
			}
		});
		return stopTimes;
	}

	@Override
	public List<Stop> stops(Set<String> gtfsStopIds) {
		List<Stop> stops = new ArrayList<>();
		forEachRow("stops.txt", row -> {
			String stopId = row.required("stop_id");
			if (gtfsStopIds.contains(stopId)) {
				stops.add(new Stop(null, stopId, row.optional("stop_code"), row.required("stop_name"),
						Double.parseDouble(row.required("stop_lat")), Double.parseDouble(row.required("stop_lon"))));
			}
		});
		return stops;
	}

	@Override
	public void close() {
		try {
			zip.close();
			Files.deleteIfExists(file);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot delete the temporary file " + file, e);
		}
	}

	private void forEachRow(String fileName, Consumer<GtfsCsvReader> action) {
		ZipEntry entry = zip.getEntry(fileName);
		if (entry == null) {
			throw new InvalidScheduleException(fileName + " is missing from the GTFS ZIP");
		}
		try (GtfsCsvReader rows = new GtfsCsvReader(zip.getInputStream(entry))) {
			while (rows.next()) {
				action.accept(rows);
			}
		}
		catch (IOException | IllegalArgumentException | DateTimeException | InvalidScheduleException e) {
			throw new InvalidScheduleException("Cannot read " + fileName + ": " + e.getMessage(), e);
		}
	}
}
