package com.latemeter.service;

import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.TUE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.ServiceTime;

class CoverageTest {

	@Test
	void oneRunIsOneTripOnOneServiceDate() {
		List<ArrivalObservation> found = List.of(
				seen(1, 1, MON), seen(1, 2, MON), seen(1, 3, MON), // trip 1 on Monday at three stops
				seen(2, 1, MON), // trip 2 on Monday
				seen(1, 1, TUE)); // trip 1 again, on Tuesday

		assertEquals(new Coverage(3, 2), Coverage.of(found));
	}

	@Test
	void noObservationsIsNone() {
		assertEquals(new Coverage(0, 0), Coverage.of(List.of()));
	}

	@Test
	void moreDaysThanTripsIsImpossible() {
		assertThrows(IllegalArgumentException.class, () -> new Coverage(1, 2));
		assertThrows(IllegalArgumentException.class, () -> new Coverage(-1, 0));
	}

	private static ArrivalObservation seen(int tripId, int stopSequence, LocalDate serviceDate) {
		ServiceTime scheduled = ServiceTime.parse("08:00:00");
		Instant arrival = scheduled.toInstant(serviceDate);
		return new ArrivalObservation(null, tripId, stopSequence, serviceDate, scheduled, arrival);
	}
}
