package com.latemeter.api;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.service.DelayStatisticsService;
import com.latemeter.service.LineStatistics;
import com.latemeter.service.SegmentDelayService;
import com.latemeter.service.ServiceCalendar;
import com.latemeter.service.TrackedLines;

/**
 * The tracked lines, use case 2 (the delays of a line by hour), the heat map of a line and its
 * directions with their stops.
 */
@RestController
@RequestMapping("/api/lines")
public class LineController {

	private final TrackedLines trackedLines;
	private final DelayStatisticsService statistics;
	private final SegmentDelayService segments;
	private final ServiceCalendar calendar;
	private final Clock clock;

	public LineController(TrackedLines trackedLines, DelayStatisticsService statistics, SegmentDelayService segments,
			ServiceCalendar calendar, Clock clock) {
		this.trackedLines = trackedLines;
		this.statistics = statistics;
		this.segments = segments;
		this.calendar = calendar;
		this.clock = clock;
	}

	/** In the order of application.yml, for a drop-down list. */
	@GetMapping
	public List<LineDto> lines() {
		return trackedLines.lines().stream().map(LineDto::of).toList();
	}

	/** @param type e.g. TRAM; case ignored */
	@GetMapping("/{type}/{number}/statistics")
	public LineStatisticsDto statistics(@PathVariable("type") String type, @PathVariable("number") String number,
			@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) {
		LineKey line = trackedLines.find(type, number).orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_LINE));
		DateRange period = RequestParameters.period(from, to, LocalDate.now(clock));
		LineStatistics result = statistics.lineStatistics(line, period);
		List<LineStatisticsDto.DayTypeHours> dayTypes = result.byDayType().keySet().stream()
				.map(dayType -> dayTypeHours(result, dayType))
				.toList();
		return new LineStatisticsDto(LineDto.of(line), period.from(), period.to(), dayTypes);
	}

	/**
	 * The heat map: the delay the line adds between neighbouring stops, by hour.
	 *
	 * @param type    e.g. TRAM; case ignored
	 * @param dayType WEEKDAY or WEEKEND; by default the type of today's timetable
	 */
	@GetMapping("/{type}/{number}/segments")
	public LineSegmentsDto segments(@PathVariable("type") String type, @PathVariable("number") String number,
			@RequestParam(name = "dayType", required = false) String dayType,
			@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) {
		LineKey line = trackedLines.find(type, number).orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_LINE));
		LocalDate today = LocalDate.now(clock);
		DayType chosenDayType = RequestParameters.dayType(dayType, calendar.dayTypeOf(today));
		DateRange period = RequestParameters.period(from, to, today);
		return LineSegmentsDto.of(segments.segments(line, chosenDayType, period), chosenDayType, period.from(),
				period.to());
	}

	/**
	 * The directions of the heat map with their stops in order, without delays: for choosing a
	 * stop along the route. Needs no period, as it comes from the timetable only.
	 *
	 * @param type    e.g. TRAM; case ignored
	 * @param dayType WEEKDAY or WEEKEND; by default the type of today's timetable
	 */
	@GetMapping("/{type}/{number}/directions")
	public LineDirectionsDto directions(@PathVariable("type") String type, @PathVariable("number") String number,
			@RequestParam(name = "dayType", required = false) String dayType) {
		LineKey line = trackedLines.find(type, number).orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_LINE));
		DayType chosenDayType = RequestParameters.dayType(dayType, calendar.dayTypeOf(LocalDate.now(clock)));
		return new LineDirectionsDto(LineDto.of(line), chosenDayType,
				segments.routes(line, chosenDayType).stream().map(LineDirectionsDto.Direction::of).toList());
	}

	private static LineStatisticsDto.DayTypeHours dayTypeHours(LineStatistics result, DayType dayType) {
		return new LineStatisticsDto.DayTypeHours(dayType,
				result.hours(dayType).stream().map(HourlyDelayDto::of).toList());
	}
}
