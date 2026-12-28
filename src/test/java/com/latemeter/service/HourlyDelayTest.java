package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HourlyDelayTest {

	private static final DelayEstimate NONE = new DelayEstimate(EstimateStatus.NOT_ENOUGH_DATA, 0, null);
	private static final Coverage NO_TRIPS = new Coverage(0, 0);

	@ParameterizedTest
	@ValueSource(ints = { -1, 24, 25 })
	void anHourOutside0To23IsRejected(int hour) {
		assertThrows(IllegalArgumentException.class, () -> new HourlyDelay(hour, NONE, NO_TRIPS));
	}

	@Test
	void hours0And23AreAllowed() {
		assertDoesNotThrow(() -> new HourlyDelay(0, NONE, NO_TRIPS));
		assertDoesNotThrow(() -> new HourlyDelay(23, NONE, NO_TRIPS));
	}

	@Test
	void anHourNeedsAnEstimateAndACoverage() {
		assertThrows(NullPointerException.class, () -> new HourlyDelay(8, null, NO_TRIPS));
		assertThrows(NullPointerException.class, () -> new HourlyDelay(8, NONE, null));
	}

	@Test
	void theSeriesHasEveryHourInOrderAndAnEmptyListForAnHourWithoutData() {
		Map<Integer, List<String>> byHour = Map.of(8, List.of("a", "b"));

		List<HourlyDelay> series = HourlyDelay.allHours(byHour,
				(hour, items) -> new HourlyDelay(hour, NONE, new Coverage(items.size(), items.isEmpty() ? 0 : 1)));

		assertEquals(HourlyDelay.HOURS_PER_DAY, series.size());
		assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23),
				series.stream().map(HourlyDelay::hour).toList());
		assertEquals(new Coverage(2, 1), series.get(8).coverage());
		assertEquals(NO_TRIPS, series.get(9).coverage());
	}
}
