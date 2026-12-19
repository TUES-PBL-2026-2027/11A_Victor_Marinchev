package com.latemeter.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.latemeter.model.StopTime;

/**
 * Which stop one trip is heading to. Positions are indexes in the list of stops and
 * not stop sequences, because GTFS allows gaps between the sequences.
 */
final class TripProgress {

	private static final Logger log = LoggerFactory.getLogger(TripProgress.class);

	/** After a longer silence the moment of arrival is only a guess. */
	private static final Duration MAX_GAP = Duration.ofSeconds(60);

	private static final int UNKNOWN = -1;
	private static final int FIRST_STOP = 0;

	private final String gtfsTripId;
	private final List<StopTime> stops;
	private final List<String> gtfsStopIds;

	private int heading = UNKNOWN;
	private Instant headingSeenAt = Instant.MIN;
	private String lastUnclearStop;

	/** @param gtfsStopIds the GTFS id of each stop, in the same order as stops */
	TripProgress(String gtfsTripId, List<StopTime> stops, List<String> gtfsStopIds) {
		this.gtfsTripId = gtfsTripId;
		this.stops = stops;
		this.gtfsStopIds = gtfsStopIds;
	}

	/**
	 * @return the stop reached at this moment; empty if there is none or if the change
	 *         itself was not seen (first snapshot of the trip, skipped stop, long silence)
	 */
	Optional<StopTime> headTo(String gtfsStopId, Instant time) {
		if (!time.isAfter(headingSeenAt)) {
			return Optional.empty();
		}
		int next = positionOf(gtfsStopId);
		if (next == UNKNOWN) {
			warnOnce(gtfsStopId);
			return Optional.empty();
		}
		int previous = heading;
		boolean changeSeen = next == previous + 1 && !isSilentAt(time);
		heading = next;
		headingSeenAt = time;
		// A trip appears in the feed after it has left its first stop, so that arrival is never real.
		return changeSeen && previous > FIRST_STOP ? Optional.of(stops.get(previous)) : Optional.empty();
	}

	/** True if nothing useful has been heard from the vehicle for too long. */
	boolean isSilentAt(Instant time) {
		return time.isAfter(headingSeenAt.plus(MAX_GAP));
	}

	private int positionOf(String gtfsStopId) {
		List<Integer> positions = IntStream.range(0, gtfsStopIds.size())
				.filter(i -> gtfsStopIds.get(i).equals(gtfsStopId))
				.boxed()
				.toList();
		if (positions.size() == 1) {
			return positions.get(0);
		}
		// A loop passes the stop more than once: only the last known position can tell which time this is.
		if (heading == UNKNOWN) {
			return UNKNOWN;
		}
		return positions.stream().filter(position -> position >= heading).findFirst().orElse(UNKNOWN);
	}

	private void warnOnce(String gtfsStopId) {
		if (!gtfsStopId.equals(lastUnclearStop)) {
			lastUnclearStop = gtfsStopId;
			log.warn("Trip {} is heading to stop {}, but its place in the trip is unclear; skipped", gtfsTripId,
					gtfsStopId);
		}
	}
}
