package com.latemeter.service;

import java.util.HashSet;
import java.util.Set;

/** What several rounds of the collection did together: for the log of the collection and the demo. */
public final class CollectionTotals {

	private int downloads;
	private int vehicles;
	private int recorded;
	private int duplicates;
	private int demoPositions;
	// A trip missing from the timetable is seen in many rounds; it counts once.
	private final Set<String> unknownTrips = new HashSet<>();

	public void add(CollectionReport round) {
		downloads++;
		vehicles += round.vehicles();
		recorded += round.recorded();
		duplicates += round.duplicates();
		demoPositions += round.demoPositions();
		unknownTrips.addAll(round.unknownTrips());
	}

	public int downloads() {
		return downloads;
	}

	public int vehicles() {
		return vehicles;
	}

	public int recorded() {
		return recorded;
	}

	public int duplicates() {
		return duplicates;
	}

	public int demoPositions() {
		return demoPositions;
	}

	public int unknownTrips() {
		return unknownTrips.size();
	}
}
