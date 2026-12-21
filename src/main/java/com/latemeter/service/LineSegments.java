package com.latemeter.service;

import java.util.List;
import java.util.Objects;

import com.latemeter.model.LineKey;

/**
 * @param directions the most frequent variant first; a second one only if the line has a variant
 *                   that ends elsewhere; empty if the line has no active trips of the day type
 */
public record LineSegments(LineKey line, List<RouteDirection> directions) {

	public LineSegments {
		Objects.requireNonNull(line, "line");
		directions = List.copyOf(directions);
	}
}
