package com.latemeter.api;

import java.time.LocalDate;
import java.util.List;

import com.latemeter.model.DayType;
import com.latemeter.model.Stop;
import com.latemeter.service.LineSegments;
import com.latemeter.service.RouteDirection;
import com.latemeter.service.SegmentDelay;

/**
 * The heat map of a line. The day type and period are the ones used, also when they came from
 * the defaults.
 *
 * @param directions the most frequent route first; one or two, or none if the line has no active
 *                   trips of the day type
 */
public record LineSegmentsDto(LineDto line, DayType dayType, LocalDate from, LocalDate to,
		List<Direction> directions) {

	static LineSegmentsDto of(LineSegments segments, DayType dayType, LocalDate from, LocalDate to) {
		return new LineSegmentsDto(LineDto.of(segments.line()), dayType, from, to,
				segments.directions().stream().map(Direction::of).toList());
	}

	/**
	 * @param trips    how many active trips run exactly this route
	 * @param stops    in order along the route
	 * @param segments in the same order, from the first stop to the last one: one per pair of
	 *                 neighbouring stops, or one across a stop that is never measured
	 */
	public record Direction(int trips, List<MapStop> stops, List<Segment> segments) {

		static Direction of(RouteDirection direction) {
			return new Direction(direction.trips(), direction.stops().stream().map(MapStop::of).toList(),
					direction.segments().stream().map(Segment::of).toList());
		}
	}

	/** @param name as published by ЦГМ, not translated */
	public record MapStop(int id, String code, String name, double latitude, double longitude) {

		static MapStop of(Stop stop) {
			return new MapStop(stop.id(), stop.code(), stop.name(), stop.latitude(), stop.longitude());
		}
	}

	/**
	 * @param viaStopId the stop in between, with no arrival in the period; null for neighbouring
	 *                  stops
	 * @param hours     the median added delay by scheduled hour of arrival at the second stop,
	 *                  0–23; negative when the line gains time
	 */
	public record Segment(int fromStopId, Integer viaStopId, int toStopId, List<HourlyDelayDto> hours) {

		static Segment of(SegmentDelay segment) {
			return new Segment(segment.from().id(), segment.via() == null ? null : segment.via().id(),
					segment.to().id(), segment.hours().stream().map(HourlyDelayDto::of).toList());
		}
	}
}
