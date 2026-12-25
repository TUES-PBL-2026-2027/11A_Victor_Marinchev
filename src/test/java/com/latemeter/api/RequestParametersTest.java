package com.latemeter.api;

import static com.latemeter.api.ApiTesting.assertError;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;

class RequestParametersTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 16); // Wednesday

	@Test
	void periodIsTheLast28DaysUpToTodayByDefault() {
		assertEquals(new DateRange(LocalDate.of(2026, 11, 19), TODAY), RequestParameters.period(null, null, TODAY));
		// An empty field of a form counts as missing.
		assertEquals(new DateRange(LocalDate.of(2026, 11, 19), TODAY), RequestParameters.period(" ", "", TODAY));
	}

	@Test
	void missingEndIsTodayAndMissingStartIs27DaysBeforeTheEnd() {
		assertEquals(new DateRange(LocalDate.of(2026, 12, 1), TODAY), RequestParameters.period("2026-12-01", null, TODAY));
		assertEquals(new DateRange(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 12, 1)),
				RequestParameters.period(null, "2026-12-01", TODAY));
		assertEquals(new DateRange(TODAY, TODAY), RequestParameters.period("2026-12-16", "2026-12-16", TODAY));
	}

	@Test
	void periodOfAtMost366DaysIsAccepted() {
		assertEquals(new DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)),
				RequestParameters.period("2026-01-01", "2027-01-01", TODAY));
		assertError(ErrorCode.INVALID_PERIOD, null, () -> RequestParameters.period("2026-01-01", "2027-01-02", TODAY));
	}

	@Test
	void startAfterEndIsInvalidPeriod() {
		assertError(ErrorCode.INVALID_PERIOD, null, () -> RequestParameters.period("2026-12-02", "2026-12-01", TODAY));
		// Without an end the period ends today, so a start in the future is after it.
		assertError(ErrorCode.INVALID_PERIOD, null, () -> RequestParameters.period("2026-12-17", null, TODAY));
	}

	@Test
	void dateThatIsNotIsoIsInvalidParameterWithItsName() {
		assertError(ErrorCode.INVALID_PARAMETER, "from", () -> RequestParameters.period("16.12.2026", null, TODAY));
		assertError(ErrorCode.INVALID_PARAMETER, "to", () -> RequestParameters.period(null, "2026-02-30", TODAY));
	}

	@Test
	void dayTypeIsTheTypeOfTodayByDefaultAndCaseIsIgnored() {
		assertEquals(DayType.WEEKDAY, RequestParameters.dayType(null, DayType.WEEKDAY));
		assertEquals(DayType.WEEKEND, RequestParameters.dayType(" ", DayType.WEEKEND));
		assertEquals(DayType.WEEKEND, RequestParameters.dayType("weekend", DayType.WEEKDAY));
		assertError(ErrorCode.INVALID_PARAMETER, "dayType", () -> RequestParameters.dayType("HOLIDAY", DayType.WEEKDAY));
	}

	@Test
	void modeIsMedianByDefaultAndCaseIsIgnored() {
		assertEquals(EstimateMode.MEDIAN, RequestParameters.mode(null));
		assertEquals(EstimateMode.PERCENTILE, RequestParameters.mode("percentile"));
		assertError(ErrorCode.INVALID_PARAMETER, "mode", () -> RequestParameters.mode("average"));
	}

	@Test
	void requiredParameterMustNotBeBlank() {
		assertEquals("ндк", RequestParameters.required(" ндк ", "query"));
		assertError(ErrorCode.INVALID_PARAMETER, "query", () -> RequestParameters.required(null, "query"));
		assertError(ErrorCode.INVALID_PARAMETER, "query", () -> RequestParameters.required("  ", "query"));
	}
}
