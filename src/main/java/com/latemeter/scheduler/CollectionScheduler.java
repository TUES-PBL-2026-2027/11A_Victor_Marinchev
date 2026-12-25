package com.latemeter.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.latemeter.service.ArrivalCollector;
import com.latemeter.service.CollectionReport;
import com.latemeter.service.FeedUnavailableException;

/**
 * Runs the collection all the time and writes a short summary in the log every few minutes.
 * Not in the demo, where DemoReplayRunner replays the whole recording at once; does nothing
 * with latemeter.collection.enabled=false.
 */
@Component
@Profile("!demo")
public class CollectionScheduler {

	private static final Logger log = LoggerFactory.getLogger(CollectionScheduler.class);

	private static final Duration SUMMARY_PERIOD = Duration.ofMinutes(5);

	private final ArrivalCollector collector;
	private final Clock clock;
	private final boolean enabled;

	private Instant summaryStart;
	private int downloads;
	private int failures;
	private int vehicles;
	private int recorded;
	private int duplicates;
	private int demoPositions;
	private final Set<String> unknownTrips = new HashSet<>();

	/** @param enabled false in the web pods of Kubernetes: only one instance may collect */
	public CollectionScheduler(ArrivalCollector collector, Clock clock,
			@Value("${latemeter.collection.enabled}") boolean enabled) {
		this.collector = collector;
		this.clock = clock;
		this.enabled = enabled;
		this.summaryStart = clock.instant();
		if (!enabled) {
			log.info("Collection is off (latemeter.collection.enabled=false): "
					+ "this instance only serves the page and the API");
		}
	}

	@Scheduled(fixedDelayString = "${latemeter.realtime.poll-interval}")
	public void collect() {
		if (!enabled) {
			return;
		}
		try {
			add(collector.collect());
		}
		catch (FeedUnavailableException e) {
			// No stack trace: during an outage this repeats every few seconds.
			failures++;
			log.warn("{}: {}", e.getMessage(), String.valueOf(e.getCause()));
		}
		catch (RuntimeException e) {
			failures++;
			log.error("Collection round failed, the next one will try again", e);
		}
		logSummaryIfDue();
	}

	private void add(CollectionReport report) {
		downloads++;
		vehicles += report.vehicles();
		recorded += report.recorded();
		duplicates += report.duplicates();
		demoPositions += report.demoPositions();
		unknownTrips.addAll(report.unknownTrips());
	}

	private void logSummaryIfDue() {
		Instant now = clock.instant();
		if (now.isBefore(summaryStart.plus(SUMMARY_PERIOD))) {
			return;
		}
		log.info("Collection: {} downloads ({} failed rounds), {} vehicle positions on the tracked lines, "
				+ "{} arrivals recorded, {} duplicates, {} unknown trips skipped",
				downloads, failures, vehicles, recorded, duplicates, unknownTrips.size());
		if (demoPositions > 0) {
			log.info("Recording for the demo: {} vehicle positions written", demoPositions);
		}
		summaryStart = now;
		demoPositions = 0;
		downloads = 0;
		failures = 0;
		vehicles = 0;
		recorded = 0;
		duplicates = 0;
		unknownTrips.clear();
	}
}
