package com.latemeter.service;

import java.util.HashSet;
import java.util.Set;

import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.RecordedFeed;

/**
 * The demo: the whole recording goes through the same collection as live data, as fast as
 * possible. Replaying it again stores nothing new: every arrival is then a duplicate.
 */
public class DemoReplayService {

	/**
	 * One hour of downloads per transaction. Live, every arrival is committed on its own; here
	 * that would make the start of the demo take minutes.
	 */
	static final int DOWNLOADS_PER_TRANSACTION = 240;

	private final RecordedFeed recording;
	private final ArrivalCollector collector;
	private final TransactionOperations transaction;

	/** @param collector a collector that reads from the same recording */
	public DemoReplayService(RecordedFeed recording, ArrivalCollector collector, TransactionOperations transaction) {
		this.recording = recording;
		this.collector = collector;
		this.transaction = transaction;
	}

	public ReplayReport replay() {
		Totals totals = new Totals();
		while (recording.hasNext()) {
			transaction.executeWithoutResult(status -> {
				for (int i = 0; i < DOWNLOADS_PER_TRANSACTION && recording.hasNext(); i++) {
					totals.add(collector.collect());
				}
			});
		}
		return new ReplayReport(totals.downloads, totals.vehicles, totals.recorded, totals.duplicates,
				totals.unknownTrips.size());
	}

	/**
	 * @param unknownTrips trips of the tracked lines missing from the imported timetable; more
	 *                     than 0 means that the timetable does not match the recording
	 */
	public record ReplayReport(int downloads, int vehicles, int recorded, int duplicates, int unknownTrips) {
	}

	private static final class Totals {

		private int downloads;
		private int vehicles;
		private int recorded;
		private int duplicates;
		private final Set<String> unknownTrips = new HashSet<>();

		void add(CollectionReport round) {
			downloads++;
			vehicles += round.vehicles();
			recorded += round.recorded();
			duplicates += round.duplicates();
			unknownTrips.addAll(round.unknownTrips());
		}
	}
}
