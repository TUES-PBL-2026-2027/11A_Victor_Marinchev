package com.latemeter.service;

import java.util.List;
import java.util.Objects;

import com.latemeter.model.Stop;

/**
 * The delay a line adds between two neighbouring stops of its route, or across one stop in
 * between that is never measured.
 *
 * @param via   the stop in between, with no arrival in the period; null for neighbouring stops
 * @param hours by the scheduled hour of arrival at {@code to}, 0–23 in order
 */
public record SegmentDelay(Stop from, Stop via, Stop to, List<HourlyDelay> hours) {

	public SegmentDelay {
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");
		hours = List.copyOf(hours);
	}

	/** Between two neighbouring stops. */
	public SegmentDelay(Stop from, Stop to, List<HourlyDelay> hours) {
		this(from, null, to, hours);
	}

	/** How many places along the route it covers: 1, or 2 across a stop. */
	public int length() {
		return via == null ? 1 : 2;
	}
}
