package com.latemeter.api;

import java.util.List;

import com.latemeter.model.DayType;
import com.latemeter.service.LineRoute;

/**
 * The directions of a line with their stops in order, for choosing a stop along the route. The
 * same directions as on the heat map. The day type is the one used, also when it came from the
 * default.
 *
 * @param directions the most frequent route first; one or two, or none if the line has no active
 *                   trips of the day type
 */
public record LineDirectionsDto(LineDto line, DayType dayType, List<Direction> directions) {

	/**
	 * @param trips how many active trips run exactly this route
	 * @param stops in order along the route
	 */
	public record Direction(int trips, List<StopDto> stops) {

		static Direction of(LineRoute route) {
			return new Direction(route.trips(), route.stops().stream().map(StopDto::of).toList());
		}
	}
}
