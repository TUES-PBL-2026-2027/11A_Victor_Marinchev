package com.latemeter.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.DateRange;
import com.latemeter.model.LineKey;
import com.latemeter.service.estimation.DelayEstimator;

/** Use case 4: the tracked lines from the most to the least punctual in a period. */
public class LineRankingService {

	static final int MINIMUM_OBSERVATIONS = 3;

	private final List<LineKey> trackedLines;
	private final ArrivalObservationRepository observations;
	private final DelayEstimator estimator;

	/** @param estimator the median, as agreed for this use case */
	public LineRankingService(List<LineKey> trackedLines, ArrivalObservationRepository observations,
			DelayEstimator estimator) {
		this.trackedLines = List.copyOf(trackedLines);
		this.observations = observations;
		this.estimator = estimator;
	}

	/**
	 * The smallest typical absolute delay first. Lines with NOT_ENOUGH_DATA come last, so they do
	 * not disappear from the list. Ties keep the order of the configuration.
	 */
	public List<RankedLine> rank(DateRange period) {
		List<RankedLine> ranked = new ArrayList<>();
		for (LineKey line : trackedLines) {
			List<ArrivalObservation> found = observations.findByLine(line, period.from(), period.to());
			ranked.add(new RankedLine(line, DelayEstimate.of(absoluteDelays(found), MINIMUM_OBSERVATIONS, estimator),
					Coverage.of(found)));
		}
		// List.sort is stable, which keeps ties in the configured order. A null delay is NOT_ENOUGH_DATA.
		ranked.sort(Comparator.comparing((RankedLine r) -> r.absoluteDelay().delay(),
				Comparator.nullsLast(Comparator.naturalOrder())));
		return List.copyOf(ranked);
	}

	/** Without the sign, so that early and late arrivals do not cancel each other out. */
	private static List<Duration> absoluteDelays(List<ArrivalObservation> found) {
		return found.stream()
				.map(ArrivalObservation::delay)
				.map(Duration::abs)
				.toList();
	}
}
