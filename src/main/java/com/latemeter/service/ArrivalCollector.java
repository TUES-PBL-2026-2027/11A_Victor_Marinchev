package com.latemeter.service;

import com.latemeter.data.feed.RealtimeFeed;
import com.latemeter.data.feed.RealtimeFeedException;
import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.model.ArrivalObservation;

/** One round of the collection: download, detect, store. */
public class ArrivalCollector {

	private final RealtimeFeed feed;
	private final ArrivalDetector detector;
	private final ArrivalObservationRepository observations;

	public ArrivalCollector(RealtimeFeed feed, ArrivalDetector detector, ArrivalObservationRepository observations) {
		this.feed = feed;
		this.detector = detector;
		this.observations = observations;
	}

	/** @throws RealtimeFeedException if the download fails; the next round continues from the same state */
	public CollectionReport collect() {
		Detection detection = detector.detect(feed.fetch());
		int recorded = 0;
		for (ArrivalObservation arrival : detection.arrivals()) {
			if (observations.save(arrival)) {
				recorded++;
			}
		}
		return new CollectionReport(detection.vehicles(), recorded, detection.arrivals().size() - recorded,
				detection.unknownTrips());
	}
}
