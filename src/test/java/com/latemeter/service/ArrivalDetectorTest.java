package com.latemeter.service;

import static com.latemeter.service.CollectionFixture.DAY;
import static com.latemeter.service.CollectionFixture.at;
import static com.latemeter.service.CollectionFixture.heading;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.VehicleSnapshot;

class ArrivalDetectorTest {

	private final CollectionFixture fixture = new CollectionFixture()
			.addTrip("T1", "A 08:00:00", "B 08:05:00", "C 08:10:00", "D 08:15:00", "E 08:20:00");

	@Test
	void stopIsReachedWhenTheVehicleStartsHeadingToTheNextOne() {
		List<ArrivalObservation> arrivals = detect(
				heading("T1", "B", "08:06:40"),
				heading("T1", "B", "08:06:55"),
				heading("T1", "C", "08:07:10"),
				heading("T1", "C", "08:07:25"));

		assertEquals(1, arrivals.size());
		ArrivalObservation arrival = arrivals.get(0);
		assertEquals(20, arrival.stopSequence());
		assertEquals(DAY, arrival.serviceDate());
		// The vehicle's own time, not the time of the download.
		assertEquals(at("08:07:10"), arrival.actualArrival());
		assertEquals(Duration.ofSeconds(130), arrival.delay());
	}

	@Test
	void earlyArrivalGivesANegativeDelay() {
		List<ArrivalObservation> arrivals = detect(heading("T1", "B", "08:03:45"), heading("T1", "C", "08:04:00"));

		assertEquals(List.of(Duration.ofMinutes(-1)), arrivals.stream().map(ArrivalObservation::delay).toList());
	}

	@Test
	void everyStopAlongTheWayIsRecordedOnce() {
		assertEquals(List.of(20, 30, 40), sequences(detect(
				heading("T1", "B", "08:05:00"),
				heading("T1", "C", "08:05:15"),
				heading("T1", "C", "08:05:30"),
				heading("T1", "D", "08:05:45"),
				heading("T1", "E", "08:06:00"))));
	}

	@Test
	void tripSeenForTheFirstTimeInTheMiddleRecordsNothingYet() {
		assertEquals(List.of(), detect(heading("T1", "D", "08:12:00")));
	}

	@Test
	void skippedStopIsNotRecorded() {
		assertEquals(List.of(40), sequences(detect(
				heading("T1", "B", "08:05:00"),
				heading("T1", "D", "08:05:15"),
				heading("T1", "E", "08:05:30"))));
	}

	@Test
	void firstAndLastStopAreNotRecorded() {
		fixture.addTrip("NEXT", "E 08:30:00", "D 08:35:00");

		assertEquals(List.of(), detect(
				heading("T1", "A", "08:00:00"),
				heading("T1", "B", "08:00:15")));
		assertEquals(List.of(), detect(
				heading("T1", "E", "08:20:00"),
				heading("NEXT", "D", "08:20:15")));
	}

	@Test
	void arrivalAfterALongSilenceIsNotRecorded() {
		assertEquals(List.of(20), sequences(detect(
				heading("T1", "B", "08:05:00"),
				heading("T1", "C", "08:06:00"),
				heading("T1", "D", "08:07:01"))));
	}

	@Test
	void positionOlderThanTheLastOneIsIgnored() {
		assertEquals(List.of(20), sequences(detect(
				heading("T1", "B", "08:05:00"),
				heading("T1", "C", "08:05:30"),
				heading("T1", "B", "08:05:15"),
				heading("T1", "C", "08:05:30"))));
	}

	@Test
	void tripMissingFromASingleDownloadIsNotForgotten() {
		fixture.addTrip("OTHER", "A 08:00:00", "B 08:05:00", "C 08:10:00");

		assertEquals(List.of(20), sequences(detect(
				heading("T1", "B", "08:05:00"),
				heading("OTHER", "B", "08:05:15"),
				heading("T1", "C", "08:05:30"))));
	}

	@Test
	void tripMissingForOverAMinuteIsForgotten() {
		// The second B is clear only while the trip is remembered, so it shows the difference.
		assertEquals(List.of(40), sequences(detectLoopWithAbsenceUntil("09:06:00")));
		assertEquals(List.of(), detectLoopWithAbsenceUntil("09:06:01"));
	}

	@Test
	void emptyDownloadForgetsNothing() {
		detect(heading("T1", "B", "08:05:00"));
		fixture.detector.detect(List.of());

		assertEquals(List.of(20), sequences(detect(heading("T1", "C", "08:05:30"))));
	}

	@Test
	void unknownAndInactiveTripsAreCountedAndSkipped() {
		fixture.addTrip("OLD", false, "A 08:00:00", "B 08:05:00", "C 08:10:00");

		Detection first = fixture.detector.detect(List.of(heading("OLD", "B", "08:05:00"),
				heading("NEW", "B", "08:05:00"), heading("T1", "B", "08:05:00")));
		Detection second = fixture.detector.detect(List.of(heading("OLD", "C", "08:05:15"),
				heading("NEW", "C", "08:05:15"), heading("T1", "C", "08:05:15")));

		assertEquals(Set.of("OLD", "NEW"), first.unknownTrips());
		assertEquals(3, first.vehicles());
		assertEquals(List.of(20), sequences(second.arrivals()));
	}

	@Test
	void vehiclesOfOtherLinesAreNotCounted() {
		Detection detection = fixture.detector
				.detect(List.of(new VehicleSnapshot("X", "A1", "B", null, at("08:05:00"))));

		assertEquals(new Detection(0, List.of(), Set.of()), detection);
	}

	@Test
	void startDateFromTheFeedIsUsedForATripAfterMidnight() {
		addNightTrip();

		ArrivalObservation arrival = detect(
				heading("NIGHT", "B", "25:11:45", DAY),
				heading("NIGHT", "C", "25:12:00", DAY)).get(0);

		assertEquals(DAY, arrival.serviceDate());
		assertEquals(Duration.ofMinutes(2), arrival.delay());
	}

	@Test
	void startDateFromTheFeedWinsOverTheClosestDate() {
		ArrivalObservation arrival = detect(
				heading("T1", "B", "08:04:45", DAY.minusDays(1)),
				heading("T1", "C", "08:05:00", DAY.minusDays(1))).get(0);

		assertEquals(DAY.minusDays(1), arrival.serviceDate());
	}

	@Test
	void missingStartDateIsFoundFromTheTimetable() {
		addNightTrip();

		ArrivalObservation arrival = detect(
				heading("NIGHT", "B", "25:11:45"),
				heading("NIGHT", "C", "25:12:00")).get(0);

		assertEquals(DAY, arrival.serviceDate());
		assertEquals(Duration.ofMinutes(2), arrival.delay());
	}

	@Test
	void repeatedStopIsTheNextOneAfterTheLastKnown() {
		fixture.addTrip("LOOP", "A 09:00:00", "B 09:05:00", "C 09:10:00", "B 09:15:00", "D 09:20:00", "B 09:25:00",
				"E 09:30:00");

		assertEquals(List.of(30, 40, 50, 60), sequences(detect(
				heading("LOOP", "C", "09:10:00"),
				heading("LOOP", "B", "09:10:15"),
				heading("LOOP", "D", "09:10:30"),
				heading("LOOP", "B", "09:10:45"),
				heading("LOOP", "E", "09:11:00"))));
	}

	@Test
	void repeatedStopWithoutAKnownPositionIsSkipped() {
		fixture.addTrip("LOOP", "A 09:00:00", "B 09:05:00", "C 09:10:00", "B 09:15:00", "D 09:20:00", "E 09:25:00");

		// The first B could be either one, so nothing is recorded for it; after C the place is clear again.
		assertEquals(List.of(30, 40), sequences(detect(
				heading("LOOP", "B", "09:05:00"),
				heading("LOOP", "C", "09:05:15"),
				heading("LOOP", "B", "09:05:30"),
				heading("LOOP", "D", "09:05:45"))));
	}

	@Test
	void stopOutsideTheTripIsSkippedAndTheTripContinues() {
		assertEquals(List.of(20, 30), sequences(detect(
				heading("T1", "B", "08:05:00"),
				heading("T1", "Z", "08:05:15"),
				heading("T1", "C", "08:05:30"),
				heading("T1", "D", "08:05:45"))));
	}

	private List<ArrivalObservation> detectLoopWithAbsenceUntil(String otherVehicleSeenAt) {
		CollectionFixture loop = new CollectionFixture()
				.addTrip("LOOP", "A 08:55:00", "B 09:00:00", "C 09:05:00", "B 09:10:00", "D 09:15:00", "E 09:20:00")
				.addTrip("OTHER", "A 09:00:00", "B 09:05:00", "C 09:10:00");
		return detect(loop,
				heading("LOOP", "C", "09:05:00"),
				heading("OTHER", "B", otherVehicleSeenAt),
				heading("LOOP", "B", "09:06:15"),
				heading("LOOP", "D", "09:06:30"));
	}

	private void addNightTrip() {
		fixture.addTrip("NIGHT", "A 25:05:00", "B 25:10:00", "C 25:15:00");
	}

	/** Each snapshot is a separate download. */
	private List<ArrivalObservation> detect(VehicleSnapshot... downloads) {
		return detect(fixture, downloads);
	}

	private static List<ArrivalObservation> detect(CollectionFixture fixture, VehicleSnapshot... downloads) {
		List<ArrivalObservation> arrivals = new ArrayList<>();
		for (VehicleSnapshot snapshot : downloads) {
			arrivals.addAll(fixture.detector.detect(List.of(snapshot)).arrivals());
		}
		return arrivals;
	}

	private static List<Integer> sequences(List<ArrivalObservation> arrivals) {
		return arrivals.stream().map(ArrivalObservation::stopSequence).toList();
	}
}
