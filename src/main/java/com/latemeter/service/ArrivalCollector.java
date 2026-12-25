package com.latemeter.service;

import java.util.List;
import java.util.Optional;

import com.latemeter.data.feed.RealtimeFeed;
import com.latemeter.data.feed.RealtimeFeedException;
import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.VehicleSnapshot;

/** One round of the collection: download, detect, store, and record for the demo if that is on. */
public class ArrivalCollector {

	private final RealtimeFeed feed;
	private final ArrivalDetector detector;
	private final ArrivalObservationRepository observations;
	private final Optional<RecordingService> recording;

	public ArrivalCollector(RealtimeFeed feed, ArrivalDetector detector, ArrivalObservationRepository observations) {
		this(feed, detector, observations, Optional.empty());
	}

	/** @param recording present when latemeter.record.enabled is true */
	public ArrivalCollector(RealtimeFeed feed, ArrivalDetector detector, ArrivalObservationRepository observations,
			Optional<RecordingService> recording) {
		this.feed = feed;
		this.detector = detector;
		this.observations = observations;
		this.recording = recording;
	}

	/** @throws FeedUnavailableException if the download fails; the next round continues from the same state */
	public CollectionReport collect() {
		// One download for both the collection and the recording.
		List<VehicleSnapshot> network;
		try {
			network = feed.fetch();
		}
		catch (RealtimeFeedException e) {
			// The message and its cause, as the scheduler logs them; the wrapper adds nothing.
			throw new FeedUnavailableException(e.getMessage(), e.getCause());
		}
		Detection detection = detector.detect(network);
		int recorded = 0;
		for (ArrivalObservation arrival : detection.arrivals()) {
			if (observations.save(arrival)) {
				recorded++;
			}
		}
		// Last, so that a failed recording (e.g. a full disk) cannot cost an arrival.
		int demoPositions = recording.map(service -> service.record(network)).orElse(0);
		return new CollectionReport(detection.vehicles(), recorded, detection.arrivals().size() - recorded,
				detection.unknownTrips(), demoPositions);
	}
}
