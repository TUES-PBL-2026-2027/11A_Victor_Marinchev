package com.latemeter.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.stream.Collectors;

import com.latemeter.model.ArrivalObservation;

/**
 * How many independent runs a group of observations comes from. One late trip gives an
 * observation at each of its stops, so 192 observations can be 13 trips on one day; the counts
 * say so. They do not change the minimum, which still counts observations.
 *
 * @param trips trip runs: one trip on one service date
 * @param days  service dates
 */
public record Coverage(int trips, int days) {

	public static final Coverage NONE = new Coverage(0, 0);

	public Coverage {
		if (trips < 0 || days < 0 || days > trips) {
			throw new IllegalArgumentException("Invalid coverage: " + trips + " trips on " + days + " days");
		}
	}

	public static Coverage of(Collection<ArrivalObservation> observations) {
		record Run(int tripId, LocalDate serviceDate) {
		}
		int trips = observations.stream().map(o -> new Run(o.tripId(), o.serviceDate())).collect(Collectors.toSet())
				.size();
		int days = observations.stream().map(ArrivalObservation::serviceDate).collect(Collectors.toSet()).size();
		return new Coverage(trips, days);
	}
}
