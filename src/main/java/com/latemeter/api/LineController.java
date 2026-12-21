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
import com.latemeter.service.TrackedLines;

/** The tracked lines and use case 2, the delays of a line by hour. */
@RestController
@RequestMapping("/api/lines")
public class LineController {

	private final TrackedLines trackedLines;
	private final DelayStatisticsService statistics;
	private final Clock clock;

	public LineController(TrackedLines trackedLines, DelayStatisticsService statistics, Clock clock) {
		this.trackedLines = trackedLines;
		this.statistics = statistics;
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

	private static LineStatisticsDto.DayTypeHours dayTypeHours(LineStatistics result, DayType dayType) {
		return new LineStatisticsDto.DayTypeHours(dayType,
				result.hours(dayType).stream().map(HourlyDelayDto::of).toList());
	}
}
