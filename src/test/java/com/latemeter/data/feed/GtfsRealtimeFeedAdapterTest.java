package com.latemeter.data.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import com.google.transit.realtime.GtfsRealtime.FeedEntity;
import com.google.transit.realtime.GtfsRealtime.FeedHeader;
import com.google.transit.realtime.GtfsRealtime.FeedMessage;
import com.google.transit.realtime.GtfsRealtime.TripDescriptor;
import com.google.transit.realtime.GtfsRealtime.VehiclePosition;
import com.latemeter.model.VehicleSnapshot;

class GtfsRealtimeFeedAdapterTest {

	/** A real download of 17 December 2026, 22:24, cut down to the tracked lines. */
	private static final Resource REAL_DOWNLOAD = new ClassPathResource("gtfs-realtime/vehicle-positions.pb");

	private static final TripDescriptor TRIP = TripDescriptor.newBuilder().setTripId("T1").setRouteId("TM5").build();
	private static final VehiclePosition VEHICLE = VehiclePosition.newBuilder().setTrip(TRIP).setStopId("S2")
			.setTimestamp(1_797_539_092L).build();

	@TempDir
	private Path folder;

	@Test
	void readsARealDownload() {
		List<VehicleSnapshot> snapshots = fetch(REAL_DOWNLOAD);

		assertEquals(40, snapshots.size());
		assertEquals(new VehicleSnapshot("TM20-TM652-11-20-21314720561", "TM20", "TM0719", null,
				Instant.parse("2026-12-17T20:24:52Z")), snapshots.get(0));
	}

	@Test
	void startDateIsReadWhenTheFeedSendsIt() throws IOException {
		assertEquals(LocalDate.of(2026, 12, 16), startDateOf("20261216"));
		assertNull(startDateOf("16.12.2026"));
	}

	@Test
	void vehiclesWithoutARequiredFieldAreSkipped() throws IOException {
		List<VehicleSnapshot> snapshots = fetch(fileWith(
				VEHICLE.toBuilder().clearTrip().build(),
				VEHICLE.toBuilder().setTrip(TRIP.toBuilder().clearRouteId()).build(),
				VEHICLE.toBuilder().clearStopId().build(),
				VEHICLE.toBuilder().clearTimestamp().build(),
				VEHICLE));

		assertEquals(List.of("T1"), snapshots.stream().map(VehicleSnapshot::tripId).toList());
	}

	@Test
	void downloadWithoutVehiclesIsNotAnError() throws IOException {
		assertEquals(List.of(), fetch(fileWith()));
	}

	@Test
	void unreadableDownloadIsReportedAsOneKindOfError() throws IOException {
		byte[] good = REAL_DOWNLOAD.getContentAsByteArray();

		assertUnreadable(folder.resolve("missing.pb"));
		assertUnreadable(Files.createFile(folder.resolve("empty.pb")));
		assertUnreadable(Files.writeString(folder.resolve("page.pb"), "<html>Service unavailable</html>"));
		assertUnreadable(Files.write(folder.resolve("cut.pb"), Arrays.copyOf(good, good.length / 2)));
	}

	private void assertUnreadable(Path file) {
		assertThrows(RealtimeFeedException.class, () -> fetch(new FileSystemResource(file)), file.toString());
	}

	private LocalDate startDateOf(String text) throws IOException {
		VehiclePosition vehicle = VEHICLE.toBuilder().setTrip(TRIP.toBuilder().setStartDate(text)).build();
		return fetch(fileWith(vehicle)).get(0).startDate();
	}

	private static List<VehicleSnapshot> fetch(Resource location) {
		return new GtfsRealtimeFeedAdapter(new GtfsRealtimeClient(location)).fetch();
	}

	private Resource fileWith(VehiclePosition... vehicles) throws IOException {
		FeedMessage.Builder message = FeedMessage.newBuilder()
				.setHeader(FeedHeader.newBuilder().setGtfsRealtimeVersion("2.0"));
		for (int i = 0; i < vehicles.length; i++) {
			message.addEntity(FeedEntity.newBuilder().setId("vehicle-" + i).setVehicle(vehicles[i]));
		}
		return new FileSystemResource(Files.write(folder.resolve("feed.pb"), message.build().toByteArray()));
	}
}
