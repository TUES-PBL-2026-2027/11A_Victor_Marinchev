package com.latemeter.service;

import java.util.List;
import java.util.Objects;

import com.latemeter.model.Stop;

/**
 * The delay a line adds between two neighbouring stops of its route.
 *
 * @param hours by the scheduled hour of arrival at {@code to}, 0–23 in order
 */
public record SegmentDelay(Stop from, Stop to, List<HourlyDelay> hours) {

	public SegmentDelay {
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");
		hours = List.copyOf(hours);
	}
}
