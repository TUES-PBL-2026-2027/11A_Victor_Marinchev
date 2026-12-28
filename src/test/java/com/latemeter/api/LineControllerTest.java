package com.latemeter.api;

import static com.latemeter.api.ApiTesting.assertError;
import static com.latemeter.api.ApiTesting.noonOn;
import static com.latemeter.service.AnalysisFixture.BUS_604;
import static com.latemeter.service.AnalysisFixture.FRI;
import static com.latemeter.service.AnalysisFixture.MON;
import static com.latemeter.service.AnalysisFixture.SUN;
import static com.latemeter.service.AnalysisFixture.TRAM_5;
import static com.latemeter.service.AnalysisFixture.TROLLEYBUS_5;
import static com.latemeter.service.AnalysisFixture.TUE;
import static com.latemeter.service.AnalysisFixture.WED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.latemeter.model.DayType;
import com.latemeter.model.Stop;
import com.latemeter.model.Trip;
import com.latemeter.model.VehicleType;
import com.latemeter.service.AnalysisFixture;
import com.latemeter.service.DelayStatisticsService;
import com.latemeter.service.EstimateStatus;
import com.latemeter.service.LineRoutes;
import com.latemeter.service.SegmentDelayService;
import com.latemeter.service.ServiceCalendar;
import com.latemeter.service.TrackedLines;
import com.latemeter.service.estimation.MedianDelayEstimator;

class LineControllerTest {

	private final AnalysisFixture f = new AnalysisFixture();
	private final ServiceCalendar calendar = new ServiceCalendar();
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
		LineRoutes routes = new LineRoutes(f.trips, f.stopTimes, f.stops);
		return new LineController(tracked,
				new DelayStatisticsService(f.observations, f.trips, new MedianDelayEstimator()),
				new SegmentDelayService(routes, f.trips, f.stopTimes, f.observations, new MedianDelayEstimator()),
				routes, calendar, clock);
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
		// One trip on three days: 3 observations, 3 trip runs, 3 days.
		assertEquals(new HourlyDelayDto(8, EstimateStatus.OK, 3, 3, 3, 120L), weekday.get(8));
		assertEquals(new HourlyDelayDto(9, EstimateStatus.NOT_ENOUGH_DATA, 1, 1, 1, null), weekday.get(9));
		assertEquals(new HourlyDelayDto(0, EstimateStatus.NOT_ENOUGH_DATA, 0, 0, 0, null), weekday.get(0));
		List<HourlyDelayDto> weekend = dto.dayTypes().get(1).hours();
		assertEquals(24, weekend.size());
		assertEquals(new HourlyDelayDto(23, EstimateStatus.NOT_ENOUGH_DATA, 0, 0, 0, null), weekend.get(23));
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
		assertEquals(new HourlyDelayDto(8, EstimateStatus.NOT_ENOUGH_DATA, 1, 1, 1, null),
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
	void segmentsHaveTheRouteWithCoordinatesAndAllHoursOfTheChosenDayType() {
		Stop a = f.stop("A");
		Stop b = f.stop("B");
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		f.arrived(trip, 1, MON, "08:00:00");
		f.arrived(trip, 2, MON, "08:06:00"); // +1:00
		f.arrived(trip, 1, TUE, "08:00:00");
		f.arrived(trip, 2, TUE, "08:06:00"); // +1:00
		f.arrived(trip, 1, WED, "08:00:00");
		f.arrived(trip, 2, WED, "08:06:30"); // +1:30

		LineSegmentsDto dto = controllerOn(SUN).segments("tram", "5", "weekday", "2026-12-14", "2026-12-20");

		assertEquals(new LineDto("5", VehicleType.TRAM), dto.line());
		assertEquals(DayType.WEEKDAY, dto.dayType());
		assertEquals(MON, dto.from());
		assertEquals(SUN, dto.to());
		assertEquals(1, dto.directions().size());
		LineSegmentsDto.Direction direction = dto.directions().getFirst();
		assertEquals(1, direction.trips());
		assertEquals(List.of(new LineSegmentsDto.MapStop(a.id(), null, "A", 42.7, 23.3),
				new LineSegmentsDto.MapStop(b.id(), null, "B", 42.7, 23.3)), direction.stops());
		LineSegmentsDto.Segment segment = direction.segments().getFirst();
		assertEquals(List.of(a.id(), b.id()), List.of(segment.fromStopId(), segment.toStopId()));
		assertNull(segment.viaStopId());
		assertEquals(24, segment.hours().size());
		// 60, 60, 90 -> median 60 s.
		assertEquals(new HourlyDelayDto(8, EstimateStatus.OK, 3, 3, 3, 60L), segment.hours().get(8));
		assertEquals(new HourlyDelayDto(9, EstimateStatus.NOT_ENOUGH_DATA, 0, 0, 0, null), segment.hours().get(9));
	}

	@Test
	void segmentAcrossAStopThatIsNeverMeasuredNamesThatStop() {
		Stop a = f.stop("A");
		Stop b = f.stop("B");
		Stop c = f.stop("C");
		Stop d = f.stop("D");
		Trip trip = f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b, c, d), "08:00:00", "08:05:00", "08:07:00", "08:10:00");
		for (LocalDate day : List.of(MON, TUE, WED)) {
			f.arrived(trip, 2, day, "08:05:00");
			f.arrived(trip, 4, day, "08:11:00"); // +1:00 from B to D
		}

		LineSegmentsDto.Direction direction = controllerOn(SUN).segments("TRAM", "5", "WEEKDAY", "2026-12-14", "2026-12-20")
				.directions().getFirst();

		assertEquals(4, direction.stops().size());
		assertEquals(2, direction.segments().size());
		assertNull(direction.segments().get(0).viaStopId());
		LineSegmentsDto.Segment across = direction.segments().get(1);
		assertEquals(List.of(b.id(), c.id(), d.id()), List.of(across.fromStopId(), across.viaStopId(), across.toStopId()));
		assertEquals(new HourlyDelayDto(8, EstimateStatus.OK, 3, 3, 3, 60L), across.hours().get(8));
	}

	@Test
	void segmentsUseTheDayTypeOfTodayAndTheLast28DaysByDefault() {
		LineSegmentsDto dto = controllerOn(SUN).segments("TRAM", "5", null, null, " ");

		assertEquals(DayType.WEEKEND, dto.dayType());
		assertEquals(LocalDate.of(2026, 11, 23), dto.from());
		assertEquals(SUN, dto.to());
		// Tram 5 has only weekday trips.
		assertEquals(List.of(), dto.directions());
	}

	@Test
	void defaultDayTypeIsWeekendOnAHolidayThatRunsTheWeekendTimetable() {
		// A Friday with the weekend service, as 25 December.
		calendar.update(Map.of(FRI, Set.of(DayType.WEEKEND)));
		LineController controller = controllerOn(FRI);

		assertEquals(DayType.WEEKEND, controller.segments("TRAM", "5", null, null, null).dayType());
		assertEquals(DayType.WEEKEND, controller.directions("TRAM", "5", null).dayType());
		assertEquals(DayType.WEEKDAY, controllerOn(FRI.minusDays(1)).directions("TRAM", "5", null).dayType());
	}

	@Test
	void wrongSegmentsRequestIsRejected() {
		LineController controller = controllerOn(SUN);

		assertError(ErrorCode.UNKNOWN_LINE, null, () -> controller.segments("TRAM", "6", null, null, null));
		assertError(ErrorCode.INVALID_PARAMETER, "dayType",
				() -> controller.segments("TRAM", "5", "holiday", null, null));
		assertError(ErrorCode.INVALID_PARAMETER, "to", () -> controller.segments("TRAM", "5", null, null, "2026-13-01"));
		assertError(ErrorCode.INVALID_PERIOD, null,
				() -> controller.segments("TRAM", "5", null, "2026-12-21", "2026-12-20"));
	}

	@Test
	void directionsHaveTheStopsInRouteOrderAndTheDayTypeUsed() {
		Stop a = f.stop("A");
		Stop b = f.stop("B");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(a, b), "08:00:00", "08:05:00");
		f.trip(TRAM_5, DayType.WEEKDAY, List.of(b, a), "09:00:00", "09:05:00");
		LineController controller = controllerOn(SUN);

		LineDirectionsDto weekday = controller.directions("tram", "5", "WEEKDAY");
		LineDirectionsDto byDefault = controller.directions("TRAM", "5", null);

		assertEquals(new LineDto("5", VehicleType.TRAM), weekday.line());
		assertEquals(DayType.WEEKDAY, weekday.dayType());
		// The fixture's one-stop trips at "НДК" are no route; on a tie the earlier trip comes first.
		StopDto atA = new StopDto(a.id(), null, "A");
		StopDto atB = new StopDto(b.id(), null, "B");
		assertEquals(List.of(new LineDirectionsDto.Direction(1, List.of(atA, atB)),
				new LineDirectionsDto.Direction(1, List.of(atB, atA))), weekday.directions());
		// Sunday: the weekend, and tram 5 has only weekday trips.
		assertEquals(DayType.WEEKEND, byDefault.dayType());
		assertEquals(List.of(), byDefault.directions());
	}

	@Test
	void wrongDirectionsRequestIsRejected() {
		LineController controller = controllerOn(SUN);

		assertError(ErrorCode.UNKNOWN_LINE, null, () -> controller.directions("TRAM", "6", null));
		assertError(ErrorCode.INVALID_PARAMETER, "dayType", () -> controller.directions("TRAM", "5", "holiday"));
	}

	@Test
	void wrongPeriodIsRejected() {
		LineController controller = controllerOn(SUN);

		assertError(ErrorCode.INVALID_PARAMETER, "from", () -> controller.statistics("TRAM", "5", "yesterday", null));
		assertError(ErrorCode.INVALID_PERIOD, null,
				() -> controller.statistics("TRAM", "5", "2025-01-01", "2026-12-20"));
	}
}
