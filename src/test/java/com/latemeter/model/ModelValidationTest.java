package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** The records reject wrong values when they are made, so a wrong value never travels further. */
class ModelValidationTest {

	private static final ServiceTime EIGHT = ServiceTime.parse("08:00:00");

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "\t" })
	void aLineNeedsANumber(String number) {
		assertThrows(IllegalArgumentException.class, () -> new LineKey(number, VehicleType.TRAM));
	}

	@Test
	void aLineNeedsAVehicleType() {
		assertThrows(NullPointerException.class, () -> new LineKey("5", null));
	}

	@Test
	void theNumberOfALineIsKeptWithoutSpaces() {
		// From application.yml or a URL: " 20" is tram 20.
		assertEquals(new LineKey("20", VehicleType.TRAM), new LineKey(" 20 ", VehicleType.TRAM));
	}

	@ParameterizedTest
	@CsvSource({ "-90.1, 23.3", "90.1, 23.3", "42.7, -180.1", "42.7, 180.1" })
	void aStopOutsideTheEarthsCoordinatesIsRejected(double latitude, double longitude) {
		assertThrows(IllegalArgumentException.class, () -> new Stop(null, "S1", "0001", "Stop", latitude, longitude));
	}

	@ParameterizedTest
	@CsvSource({ "-90, -180", "90, 180", "0, 0" })
	void theLimitsOfTheCoordinatesAreAllowed(double latitude, double longitude) {
		assertDoesNotThrow(() -> new Stop(null, "S1", null, "Stop", latitude, longitude));
	}

	@Test
	void aStopNeedsItsGtfsIdAndName() {
		assertThrows(NullPointerException.class, () -> new Stop(null, null, "0001", "Stop", 42.7, 23.3));
		assertThrows(NullPointerException.class, () -> new Stop(null, "S1", "0001", null, 42.7, 23.3));
	}

	@Test
	void aStopSequenceCannotBeNegative() {
		assertThrows(IllegalArgumentException.class, () -> new StopTime(1, -1, 1, EIGHT));
		assertDoesNotThrow(() -> new StopTime(1, 0, 1, EIGHT));
	}

	@Test
	void aStopTimeNeedsItsScheduledArrival() {
		assertThrows(NullPointerException.class, () -> new StopTime(1, 1, 1, null));
	}
}
