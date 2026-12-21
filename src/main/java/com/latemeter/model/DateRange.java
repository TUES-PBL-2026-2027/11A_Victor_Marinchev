package com.latemeter.model;

import java.time.LocalDate;
import java.util.Objects;

/** A period of service dates; both ends are inclusive. */
public record DateRange(LocalDate from, LocalDate to) {

	public DateRange {
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");
		if (from.isAfter(to)) {
			throw new IllegalArgumentException("Period start " + from + " is after its end " + to);
		}
	}
}
