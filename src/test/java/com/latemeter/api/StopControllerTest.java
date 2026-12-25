package com.latemeter.api;

import static com.latemeter.api.ApiTesting.assertError;
import static com.latemeter.api.ApiTesting.noonOn;
import static com.latemeter.service.AnalysisFixture.FRI;
import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.SAT;
import static com.latemeter.service.AnalysisFixture.SUN;
import static com.latemeter.service.AnalysisFixture.TRAM_5;
import static com.latemeter.service.AnalysisFixture.TUE;
import static com.latemeter.service.AnalysisFixture.WED;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.latemeter.model.DayType;
import com.latemeter.model.Stop;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;
import com.latemeter.service.AnalysisFixture;
import com.latemeter.service.EstimateStatus;
import com.latemeter.service.NoDataReason;
import com.latemeter.service.RealisticScheduleService;
import com.latemeter.service.ServiceCalendar;
import com.latemeter.service.StopService;
import com.latemeter.service.TrackedLines;
import com.latemeter.service.estimation.MedianDelayEstimator;
import com.latemeter.service.estimation.PercentileDelayEstimator;

class StopControllerTest {

	private static final LineDto TRAM_5_DTO = new LineDto("5", VehicleType.TRAM);

	private final AnalysisFixture f = new AnalysisFixture();
	private final ServiceCalendar calendar = new ServiceCalendar();

	private String stopId;

	/**
	 * At the fixture's stop "НДК", tram 5 on weekdays: 08:05 late by 1, 2 and 4 min (median 2,
	 * 90th percentile 4), and a night trip at 25:10 never seen. On weekends: 08:30, once.
	 */
	@BeforeEach
	void tramFiveAtTheStop() {
		Trip tram0805 = f.trip(TRAM_5, DayType.WEEKDAY, "08:05:00");
		// In the middle of its route, never seen anywhere: no reason can be given.
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(f.stop("Преди"), f.stop, f.stop("След")), "25:05:00", "25:10:00",
				"25:15:00");
		Trip weekend0830 = f.trip(TRAM_5, DayType.WEEKEND, "08:30:00");
		f.arrived(tram0805, MON, "08:06:00");
		f.arrived(tram0805, TUE, "08:07:00");
		f.arrived(tram0805, WED, "08:09:00");
		f.arrived(weekend0830, SAT, "08:31:00");
		stopId = String.valueOf(f.stop.id());
	}

	private StopController controllerOn(LocalDate today) {
		return new StopController(new StopService(f.stops), new TrackedLines(List.of(TRAM_5)),
				new RealisticScheduleService(f.stopTimes, f.observations, f.trips, f.routes),
				new MedianDelayEstimator(), new PercentileDelayEstimator(90), calendar, noonOn(today));
	}

	@Test
	void timetableHasEveryTripWithClockTimesStatusCountAndWholeSeconds() {
		TimetableDto dto = controllerOn(SUN).timetable(stopId, "WEEKDAY", "median", "2026-12-14", "2026-12-20");

		assertEquals(new StopDto(f.stop.id(), null, "НДК"), dto.stop());
		assertEquals(DayType.WEEKDAY, dto.dayType());
		assertEquals(EstimateMode.MEDIAN, dto.mode());
		assertEquals(MON, dto.from());
		assertEquals(SUN, dto.to());
		assertEquals(List.of(
				new TimetableRowDto(TRAM_5_DTO, "Център", "08:05:00", "08:07:00", EstimateStatus.OK, 3, 120L, null),
				// 25:10:00 in the timetable is 01:10 on the clock; it stays last, as the last trip of the day.
				new TimetableRowDto(TRAM_5_DTO, "Център", "01:10:00", null, EstimateStatus.NOT_ENOUGH_DATA, 0, null,
						null)),
				dto.arrivals());
	}

	@Test
	void tripWithoutAnyDaySaysWhyWhenItIsKnown() {
		Trip seenLater = f.trip(TRAM_5, DayType.WEEKDAY, List.of(f.stop("Преди"), f.stop, f.stop("След")),
				"09:00:00", "09:05:00", "09:10:00");
		f.arrived(seenLater, 3, MON, "09:12:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(f.stop, f.stop("След")), "10:00:00", "10:05:00");

		TimetableDto dto = controllerOn(SUN).timetable(stopId, "WEEKDAY", null, "2026-12-14", "2026-12-20");

		// 08:05 has days; 09:05 was measured at its last stop only; 10:00 starts here; 01:10 never seen.
		assertEquals(Arrays.asList(null, NoDataReason.MEASURED_ELSEWHERE, NoDataReason.FIRST_STOP, null),
				dto.arrivals().stream().map(TimetableRowDto::noData).toList());
	}

	@Test
	void modeChoosesTheStrategy() {
		StopController controller = controllerOn(SUN);

		TimetableRowDto median = controller.timetable(stopId, "WEEKDAY", "median", null, null).arrivals().get(0);
		TimetableRowDto percentile = controller.timetable(stopId, "WEEKDAY", "percentile", null, null).arrivals()
				.get(0);

		assertEquals(120L, median.delaySeconds());
		assertEquals("08:07:00", median.expected());
		assertEquals(240L, percentile.delaySeconds());
		assertEquals("08:09:00", percentile.expected());
	}

	@Test
	void defaultsAreTodaysDayTypeMedianAndTheLast28Days() {
		TimetableDto weekday = controllerOn(WED).timetable(stopId, null, null, null, null);
		TimetableDto weekend = controllerOn(SUN).timetable(stopId, "", "", "", "");

		assertEquals(DayType.WEEKDAY, weekday.dayType());
		assertEquals(EstimateMode.MEDIAN, weekday.mode());
		assertEquals(LocalDate.of(2026, 11, 19), weekday.from());
		assertEquals(WED, weekday.to());
		assertEquals(120L, weekday.arrivals().get(0).delaySeconds());
		assertEquals(DayType.WEEKEND, weekend.dayType());
		// One day: a value, but marked as few data.
		assertEquals(List.of(new TimetableRowDto(TRAM_5_DTO, "Център", "08:30:00", "08:31:00",
				EstimateStatus.FEW_DATA, 1, 60L, null)), weekend.arrivals());
	}

	@Test
	void defaultDayTypeIsWeekendOnAHolidayThatRunsTheWeekendTimetable() {
		// A Friday with the weekend service, as 25 December.
		calendar.update(Map.of(FRI, Set.of(DayType.WEEKEND)));

		TimetableDto holiday = controllerOn(FRI).timetable(stopId, null, null, null, null);
		TripHistoryDto history = controllerOn(FRI).history(stopId, "TRAM", "5", "08:30:00", null, null, null, null);

		assertEquals(DayType.WEEKEND, holiday.dayType());
		assertEquals("08:30:00", holiday.arrivals().get(0).scheduled());
		assertEquals(DayType.WEEKEND, history.dayType());
	}

	@Test
	void stopThatDoesNotExistIsUnknown() {
		StopController controller = controllerOn(SUN);

		assertError(ErrorCode.UNKNOWN_STOP, null, () -> controller.timetable("9999", null, null, null, null));
		assertError(ErrorCode.UNKNOWN_STOP, null, () -> controller.timetable("ndk", null, null, null, null));
	}

	@Test
	void wrongParametersOfTheTimetableAreRejected() {
		StopController controller = controllerOn(SUN);

		assertError(ErrorCode.INVALID_PARAMETER, "dayType",
				() -> controller.timetable(stopId, "HOLIDAY", null, null, null));
		assertError(ErrorCode.INVALID_PARAMETER, "mode", () -> controller.timetable(stopId, null, "mean", null, null));
		assertError(ErrorCode.INVALID_PARAMETER, "to", () -> controller.timetable(stopId, null, null, null, "today"));
		assertError(ErrorCode.INVALID_PERIOD, null,
				() -> controller.timetable(stopId, null, null, "2026-12-20", "2026-12-14"));
	}

	@Test
	void historyHasEveryDayOfTheTripWithClockTimesAndWholeSeconds() {
		TripHistoryDto dto = controllerOn(SUN).history(stopId, "tram", "5", "08:05:00", "WEEKDAY", "median",
				"2026-12-14", "2026-12-20");

		assertEquals(new TripHistoryDto(new StopDto(f.stop.id(), null, "НДК"), TRAM_5_DTO, "08:05:00", DayType.WEEKDAY,
				EstimateMode.MEDIAN, MON, SUN, EstimateStatus.OK, 3, 120L, List.of(
						new TripHistoryDto.Day(MON, "08:06:00", 60),
						new TripHistoryDto.Day(TUE, "08:07:00", 120),
						new TripHistoryDto.Day(WED, "08:09:00", 240))), dto);
	}

	@Test
	void historyFollowsTheModeAndTheDefaults() {
		StopController controller = controllerOn(SUN);

		TripHistoryDto percentile = controller.history(stopId, "TRAM", "5", "08:05:00", "WEEKDAY", "percentile", null,
				null);
		TripHistoryDto weekend = controller.history(stopId, "TRAM", "5", " 08:30:00 ", null, null, null, null);

		assertEquals(240L, percentile.delaySeconds());
		assertEquals(DayType.WEEKEND, weekend.dayType());
		assertEquals(EstimateMode.MEDIAN, weekend.mode());
		assertEquals(LocalDate.of(2026, 11, 23), weekend.from());
		assertEquals(SUN, weekend.to());
		assertEquals(EstimateStatus.FEW_DATA, weekend.status());
		assertEquals(1, weekend.observations());
		assertEquals(60L, weekend.delaySeconds());
		assertEquals(List.of(new TripHistoryDto.Day(SAT, "08:31:00", 60)), weekend.days());
	}

	@Test
	void historyOfANightTripUsesItsClockTime() {
		TripHistoryDto dto = controllerOn(SUN).history(stopId, "TRAM", "5", "01:10:00", "WEEKDAY", null, null, null);

		assertEquals("01:10:00", dto.scheduled());
		assertEquals(List.of(), dto.days());
		assertEquals(EstimateStatus.NOT_ENOUGH_DATA, dto.status());
	}

	@Test
	void wrongPathOrParametersOfTheHistoryAreRejected() {
		StopController controller = controllerOn(SUN);

		assertError(ErrorCode.UNKNOWN_STOP, null,
				() -> controller.history("9999", "TRAM", "5", "08:05:00", null, null, null, null));
		assertError(ErrorCode.UNKNOWN_LINE, null,
				() -> controller.history(stopId, "TRAM", "99", "08:05:00", null, null, null, null));
		assertError(ErrorCode.UNKNOWN_LINE, null,
				() -> controller.history(stopId, "SHIP", "5", "08:05:00", null, null, null, null));
		for (String time : new String[] { null, " ", "8:05:00", "08:05", "24:00:00", "25:10:00", "08:05:00.5" }) {
			assertError(ErrorCode.INVALID_PARAMETER, "time",
					() -> controller.history(stopId, "TRAM", "5", time, null, null, null, null));
		}
		assertError(ErrorCode.INVALID_PARAMETER, "mode",
				() -> controller.history(stopId, "TRAM", "5", "08:05:00", null, "mean", null, null));
		assertError(ErrorCode.INVALID_PERIOD, null,
				() -> controller.history(stopId, "TRAM", "5", "08:05:00", null, null, "2026-12-20", "2026-12-14"));
	}

	@Test
	void stopsAreFoundByCodeOrPartOfTheName() {
		Stop ndkCode = f.stops.upsert(new Stop(null, "S1", "1806", "Бул. България", 42.68, 23.31));
		Stop metro = f.stop("Метростанция НДК");
		f.trip(TRAM_5, DayType.WEEKDAY, ndkCode, "08:00:00");
		f.trip(TRAM_5, DayType.WEEKDAY, metro, "08:10:00");
		StopController controller = controllerOn(SUN);

		assertEquals(List.of(new StopDto(ndkCode.id(), "1806", "Бул. България")), controller.search("1806"));
		assertEquals(List.of(new StopDto(metro.id(), null, "Метростанция НДК"), new StopDto(f.stop.id(), null, "НДК")),
				controller.search(" ндк "));
	}

	@Test
	void atMost20StopsAreFound() {
		IntStream.rangeClosed(1, 25).forEach(i -> f.trip(TRAM_5, DayType.WEEKDAY, f.stop("Спирка " + i), "08:00:00"));

		assertEquals(20, controllerOn(SUN).search("спирка").size());
	}

	@Test
	void searchNeedsAQuery() {
		StopController controller = controllerOn(SUN);

		assertError(ErrorCode.INVALID_PARAMETER, "query", () -> controller.search(null));
		assertError(ErrorCode.INVALID_PARAMETER, "query", () -> controller.search(" "));
	}
}
