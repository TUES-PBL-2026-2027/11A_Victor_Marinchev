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

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.latemeter.model.DayType;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;
import com.latemeter.service.AnalysisFixture;
import com.latemeter.service.EstimateStatus;
import com.latemeter.service.LineRankingService;
import com.latemeter.service.estimation.MedianDelayEstimator;

class RankingControllerTest {

	private final AnalysisFixture f = new AnalysisFixture();

	/** Tram 5: +1, +2, +4 min (median 2). Bus 604: -1, -1, +3 min (median without sign 1). */
	@BeforeEach
	void delays() {
		Trip tram = f.trip(TRAM_5, DayType.WEEKDAY, "08:05:00");
		Trip bus = f.trip(BUS_604, DayType.WEEKDAY, "08:10:00");
		f.arrived(tram, MON, "08:06:00");
		f.arrived(tram, TUE, "08:07:00");
		f.arrived(tram, WED, "08:09:00");
		f.arrived(bus, MON, "08:09:00");
		f.arrived(bus, TUE, "08:09:00");
		f.arrived(bus, WED, "08:13:00");
	}

	private RankingController controllerOn(LocalDate today) {
		return new RankingController(new LineRankingService(List.of(TRAM_5, TROLLEYBUS_5, BUS_604), f.observations,
				new MedianDelayEstimator()), noonOn(today));
	}

	@Test
	void linesFromTheMostPunctualWithStatusCountAndWholeSeconds() {
		RankingDto dto = controllerOn(SUN).ranking("2026-12-14", "2026-12-20");

		assertEquals(MON, dto.from());
		assertEquals(SUN, dto.to());
		assertEquals(List.of(
				new RankingDto.Entry(new LineDto("604", VehicleType.BUS), EstimateStatus.OK, 3, 3, 3, 60L),
				new RankingDto.Entry(new LineDto("5", VehicleType.TRAM), EstimateStatus.OK, 3, 3, 3, 120L),
				new RankingDto.Entry(new LineDto("5", VehicleType.TROLLEYBUS), EstimateStatus.NOT_ENOUGH_DATA, 0, 0,
						0, null)),
				dto.lines());
	}

	@Test
	void defaultPeriodIsTheLast28DaysUpToToday() {
		RankingDto dto = controllerOn(LocalDate.of(2027, 1, 12)).ranking(null, null);

		assertEquals(LocalDate.of(2026, 12, 16), dto.from());
		assertEquals(LocalDate.of(2027, 1, 12), dto.to());
		// Only Wednesday is in it: one observation per line is not enough, so the configured order stays.
		assertEquals(List.of(1, 0, 1), dto.lines().stream().map(RankingDto.Entry::observations).toList());
		assertEquals(List.of(EstimateStatus.NOT_ENOUGH_DATA), dto.lines().stream().map(RankingDto.Entry::status)
				.distinct().toList());
	}

	@Test
	void wrongPeriodIsRejected() {
		RankingController controller = controllerOn(SUN);

		assertError(ErrorCode.INVALID_PARAMETER, "from", () -> controller.ranking("2026-13-01", null));
		assertError(ErrorCode.INVALID_PERIOD, null, () -> controller.ranking("2025-12-01", "2026-12-20"));
	}
}
