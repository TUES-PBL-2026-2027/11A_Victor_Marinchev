package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.latemeter.model.LineKey;
import com.latemeter.model.VehicleType;

class TrackedLinesTest {

	private static final LineKey TRAM_5 = new LineKey("5", VehicleType.TRAM);
	private static final LineKey TROLLEYBUS_5 = new LineKey("5", VehicleType.TROLLEYBUS);

	private final TrackedLines tracked = new TrackedLines(List.of(TRAM_5, TROLLEYBUS_5));

	@Test
	void atLeastOneLineMustBeTracked() {
		assertThrows(IllegalArgumentException.class, () -> new TrackedLines(List.of()));
	}

	@Test
	void theListCannotBeChangedFromOutside() {
		List<LineKey> lines = new ArrayList<>(List.of(TRAM_5));
		TrackedLines fromList = new TrackedLines(lines);

		lines.add(TROLLEYBUS_5);

		assertEquals(List.of(TRAM_5), fromList.lines());
	}

	@Test
	void aLineIsFoundByTypeAndNumberWithCaseIgnored() {
		assertEquals(Optional.of(TROLLEYBUS_5), tracked.find("trolleybus", "5"));
		assertEquals(Optional.of(TRAM_5), tracked.find("TRAM", "5"));
	}

	@Test
	void anUnknownTypeOrNumberIsNotFound() {
		assertTrue(tracked.find("BUS", "5").isEmpty());
		assertTrue(tracked.find("TRAM", "6").isEmpty());
		assertTrue(tracked.find("SUBMARINE", "5").isEmpty());
	}
}
