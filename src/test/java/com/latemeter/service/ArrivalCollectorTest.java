package com.latemeter.service;

import static com.latemeter.service.CollectionFixture.heading;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.VehicleSnapshot;

class ArrivalCollectorTest {

	private final CollectionFixture fixture = new CollectionFixture()
			.addTrip("T1", "A 08:00:00", "B 08:05:00", "C 08:10:00");

	@Test
	void arrivalsAreStored() {
		collect(heading("T1", "B", "08:06:00"));

		CollectionReport report = collect(heading("T1", "C", "08:06:15"));

		assertEquals(new CollectionReport(1, 1, 0, Set.of()), report);
		assertEquals(List.of(20), fixture.stored().stream().map(ArrivalObservation::stopSequence).toList());
	}

	@Test
	void arrivalSeenAgainIsADuplicateAndTheFirstOneIsKept() {
		collect(heading("T1", "B", "08:06:00"));
		collect(heading("T1", "C", "08:06:15"));
		List<ArrivalObservation> before = fixture.stored();

		collect(heading("T1", "B", "08:06:30"));
		CollectionReport report = collect(heading("T1", "C", "08:06:45"));

		assertEquals(new CollectionReport(1, 0, 1, Set.of()), report);
		assertEquals(before, fixture.stored());
	}

	private CollectionReport collect(VehicleSnapshot snapshot) {
		return new ArrivalCollector(() -> List.of(snapshot), fixture.detector, fixture.observations).collect();
	}
}
