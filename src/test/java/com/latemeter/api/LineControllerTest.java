package com.latemeter.api;

import static com.latemeter.api.ApiTesting.assertError;
import static com.latemeter.api.ApiTesting.noonOn;
import static com.latemeter.service.AnalysisFixture.BUS_604;
import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.SUN;
import static com.latemeter.service.AnalysisFixture.TRAM_5;
import static com.latemeter.service.AnalysisFixture.TROLLEYBUS_5;
import static com.latemeter.service.AnalysisFixture.TUE;
import static com.latemeter.service.AnalysisFixture.WED;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.latemeter.model.DayType;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;
import com.latemeter.service.AnalysisFixture;
import com.latemeter.service.DelayStatisticsService;
import com.latemeter.service.EstimateStatus;
import com.latemeter.service.TrackedLines;
import com.latemeter.service.estimation.MedianDelayEstimator;

class LineControllerTest {

	private final AnalysisFixture f = new AnalysisFixture();
	private final TrackedLines tracked = new TrackedLines(List.of(TRAM_5, TROLLEYBUS_5, BUS_604));

	/** Tram 5 at 08:05 on weekdays: +1, +2, +4 min; at 09:05 only once. */
	@BeforeEach
	void weekdayMornings() {
		Trip tram0805 = f.trip(TRAM_5, DayType.WEEKDAY, "08:05:00");
		Trip tram0905 = f.trip(TRAM_5, DayType.WEEKDAY, "09:05:00");
		f.arrived(tram0805, MON, "08:06:00");
		f.arrived(tram0805, TUE, "08:07:00");
		f.arrived(tram0805, WED, "08:09:00");
		f.arrived(tram0905, MON, "09:05:30");
	}

	private LineController controllerOn(LocalDate today) {
		return controller(noonOn(today));
	}

	private LineController controller(Clock clock) {
		return new LineController(tracked,
				new DelayStatisticsService(f.observations, f.trips, new MedianDelayEstimator()), clock);
	}

	@Test
	void linesAreTheTrackedOnesInTheConfiguredOrder() {
		assertEquals(List.of(new LineDto("5", VehicleType.TRAM), new LineDto("5", VehicleType.TROLLEYBUS),
				new LineDto("604", VehicleType.BUS)), controllerOn(SUN).lines());
	}

	@Test
	void statisticsHaveAll24HoursOfBothDayTypesWithStatusCountAndWholeSeconds() {
		LineStatisticsDto dto = controllerOn(SUN).statistics("TRAM", "5", "2026-12-14", "2026-12-20");

		assertEquals(new LineDto("5", VehicleType.TRAM), dto.line());
		assertEquals(MON, dto.from());
		assertEquals(SUN, dto.to());
		assertEquals(List.of(DayType.WEEKDAY, DayType.WEEKEND),
				dto.dayTypes().stream().map(LineStatisticsDto.DayTypeHours::dayType).toList());
		List<HourlyDelayDto> weekday = dto.dayTypes().get(0).hours();
		assertEquals(24, weekday.size());
		assertEquals(new HourlyDelayDto(8, EstimateStatus.OK, 3, 120L), weekday.get(8));
		assertEquals(new HourlyDelayDto(9, EstimateStatus.NOT_ENOUGH_DATA, 1, null), weekday.get(9));
		assertEquals(new HourlyDelayDto(0, EstimateStatus.NOT_ENOUGH_DATA, 0, null), weekday.get(0));
		List<HourlyDelayDto> weekend = dto.dayTypes().get(1).hours();
		assertEquals(24, weekend.size());
		assertEquals(new HourlyDelayDto(23, EstimateStatus.NOT_ENOUGH_DATA, 0, null), weekend.get(23));
	}

	@Test
	void defaultPeriodIsTheLast28DaysUpToToday() {
		// Sunday 20 Dec: from 23 Nov, so Monday to Wednesday are in it.
		LineStatisticsDto recent = controllerOn(SUN).statistics("TRAM", "5", null, null);
		// 12 Jan: from 16 Dec, so only Wednesday is in it.
		LineStatisticsDto later = controllerOn(LocalDate.of(2027, 1, 12)).statistics("TRAM", "5", null, null);

		assertEquals(LocalDate.of(2026, 11, 23), recent.from());
		assertEquals(SUN, recent.to());
		assertEquals(3, recent.dayTypes().get(0).hours().get(8).observations());
		assertEquals(LocalDate.of(2026, 12, 16), later.from());
		assertEquals(new HourlyDelayDto(8, EstimateStatus.NOT_ENOUGH_DATA, 1, null),
				later.dayTypes().get(0).hours().get(8));
	}

	@Test
	void typeInThePathIgnoresCase() {
		assertEquals(new LineDto("5", VehicleType.TROLLEYBUS),
				controllerOn(SUN).statistics("trolleybus", "5", null, null).line());
	}

	@Test
	void lineThatIsNotTrackedIsUnknown() {
		LineController controller = controllerOn(SUN);

		assertError(ErrorCode.UNKNOWN_LINE, null, () -> controller.statistics("TRAM", "6", null, null));
		assertError(ErrorCode.UNKNOWN_LINE, null, () -> controller.statistics("BUS", "5", null, null));
		assertError(ErrorCode.UNKNOWN_LINE, null, () -> controller.statistics("BOAT", "5", null, null));
	}

	@Test
	void wrongPeriodIsRejected() {
		LineController controller = controllerOn(SUN);

		assertError(ErrorCode.INVALID_PARAMETER, "from", () -> controller.statistics("TRAM", "5", "yesterday", null));
		assertError(ErrorCode.INVALID_PERIOD, null,
				() -> controller.statistics("TRAM", "5", "2025-01-01", "2026-12-20"));
	}
}
