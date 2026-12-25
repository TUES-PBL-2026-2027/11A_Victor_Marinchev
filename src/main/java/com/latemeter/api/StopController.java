package com.latemeter.api;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.latemeter.model.DateRange;
import com.latemeter.model.DayType;
import com.latemeter.model.LineKey;
import com.latemeter.model.Stop;
import com.latemeter.service.RealisticScheduleService;
import com.latemeter.service.ServiceCalendar;
import com.latemeter.service.StopService;
import com.latemeter.service.TrackedLines;
import com.latemeter.service.TripHistory;
import com.latemeter.service.estimation.DelayEstimator;

/**
 * Finding a stop, use case 3 (its realistic timetable) and the history of one of its trips.
 * In the Strategy pattern this controller is the client: it chooses the DelayEstimator, the
 * service only uses it.
 */
@RestController
@RequestMapping("/api/stops")
public class StopController {

	/** Enough for a drop-down list; the passenger types more letters to narrow it. */
	static final int MAX_STOPS = 20;

	private final StopService stops;
	private final TrackedLines trackedLines;
	private final RealisticScheduleService timetable;
	private final DelayEstimator median;
	private final DelayEstimator percentile;
	private final ServiceCalendar calendar;
	private final Clock clock;

	public StopController(StopService stops, TrackedLines trackedLines, RealisticScheduleService timetable,
			@Qualifier("medianEstimator") DelayEstimator median,
			@Qualifier("percentileEstimator") DelayEstimator percentile, ServiceCalendar calendar, Clock clock) {
		this.stops = stops;
		this.trackedLines = trackedLines;
		this.timetable = timetable;
		this.median = median;
		this.percentile = percentile;
		this.calendar = calendar;
		this.clock = clock;
	}

	/** @param query the stop's code, or part of its name; case ignored */
	@GetMapping
	public List<StopDto> search(@RequestParam(name = "query", required = false) String query) {
		return stops.search(RequestParameters.required(query, "query"), MAX_STOPS).stream()
				.map(StopDto::of)
				.toList();
	}

	/**
	 * @param stopId  the id from the search
	 * @param dayType WEEKDAY or WEEKEND; by default the type of today's timetable
	 * @param mode    median (default) or percentile
	 */
	@GetMapping("/{stopId}/timetable")
	public TimetableDto timetable(@PathVariable("stopId") String stopId,
			@RequestParam(name = "dayType", required = false) String dayType,
			@RequestParam(name = "mode", required = false) String mode,
			@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) {
		Stop stop = findStop(stopId);
		LocalDate today = LocalDate.now(clock);
		DayType chosenDayType = RequestParameters.dayType(dayType, calendar.dayTypeOf(today));
		EstimateMode chosenMode = RequestParameters.mode(mode);
		DateRange period = RequestParameters.period(from, to, today);
		List<TimetableRowDto> rows = timetable.timetable(stop.id(), chosenDayType, period, estimator(chosenMode))
				.stream()
				.map(TimetableRowDto::of)
				.toList();
		return new TimetableDto(StopDto.of(stop), chosenDayType, chosenMode, period.from(), period.to(), rows);
	}

	/**
	 * One trip of the timetable, day by day: the chart under a row of the page.
	 *
	 * @param type    e.g. TRAM; case ignored
	 * @param time    the scheduled clock time "HH:MM:SS", as in the timetable rows
	 * @param dayType WEEKDAY or WEEKEND; by default the type of today's timetable
	 * @param mode    median (default) or percentile
	 */
	@GetMapping("/{stopId}/lines/{type}/{number}/history")
	public TripHistoryDto history(@PathVariable("stopId") String stopId, @PathVariable("type") String type,
			@PathVariable("number") String number,
			@RequestParam(name = "time", required = false) String time,
			@RequestParam(name = "dayType", required = false) String dayType,
			@RequestParam(name = "mode", required = false) String mode,
			@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) {
		Stop stop = findStop(stopId);
		LineKey line = trackedLines.find(type, number).orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_LINE));
		LocalTime scheduled = RequestParameters.clockTime(time, "time");
		LocalDate today = LocalDate.now(clock);
		DayType chosenDayType = RequestParameters.dayType(dayType, calendar.dayTypeOf(today));
		EstimateMode chosenMode = RequestParameters.mode(mode);
		DateRange period = RequestParameters.period(from, to, today);
		TripHistory history = timetable.history(stop.id(), line, scheduled, chosenDayType, period,
				estimator(chosenMode));
		return new TripHistoryDto(StopDto.of(stop), LineDto.of(line), Formats.clock(scheduled), chosenDayType,
				chosenMode, period.from(), period.to(), history.estimate().status(), history.estimate().observations(),
				Formats.seconds(history.estimate().delay()), history.days().stream().map(TripHistoryDto.Day::of).toList());
	}

	private DelayEstimator estimator(EstimateMode mode) {
		return switch (mode) {
			case MEDIAN -> median;
			case PERCENTILE -> percentile;
		};
	}

	/** A wrong id in the path is "no such stop", as a wrong line is "no such line". */
	private Stop findStop(String stopId) {
		int id;
		try {
			id = Integer.parseInt(stopId.strip());
		}
		catch (NumberFormatException e) {
			throw new ApiException(ErrorCode.UNKNOWN_STOP);
		}
		return stops.find(id).orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_STOP));
	}
}
