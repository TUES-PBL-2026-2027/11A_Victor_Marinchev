package com.latemeter.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VehicleTypeTest {

	@Test
	void translatesStandardGtfsRouteTypes() {
		assertEquals(Optional.of(VehicleType.TRAM), VehicleType.fromGtfsRouteType(0));
		assertEquals(Optional.of(VehicleType.METRO), VehicleType.fromGtfsRouteType(1));
		assertEquals(Optional.of(VehicleType.BUS), VehicleType.fromGtfsRouteType(3));
		assertEquals(Optional.of(VehicleType.TROLLEYBUS), VehicleType.fromGtfsRouteType(11));
	}

	@ParameterizedTest
	@ValueSource(ints = { -1, 2, 4, 7, 12, 700 })
	void unknownRouteTypeGivesEmpty(int routeType) {
		assertTrue(VehicleType.fromGtfsRouteType(routeType).isEmpty());
	}
}
