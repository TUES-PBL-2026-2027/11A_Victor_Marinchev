package com.latemeter.scheduler;

import static com.latemeter.service.CollectionFixture.heading;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.latemeter.data.feed.RealtimeFeed;
import com.latemeter.data.feed.RealtimeFeedException;
import com.latemeter.service.ArrivalCollector;
import com.latemeter.service.CollectionFixture;

class CollectionSchedulerTest {

	private final CollectionFixture fixture = new CollectionFixture()
			.addTrip("T1", "A 08:00:00", "B 08:05:00", "C 08:10:00");

	@Test
	void failedRoundsDoNotStopTheCollection() {
		Queue<RealtimeFeed> rounds = new ArrayDeque<>(List.of(
				() -> List.of(heading("T1", "B", "08:06:00")),
				() -> {
					throw new RealtimeFeedException("No connection", new IOException("timeout"));
				},
				() -> {
					throw new IllegalStateException("The database is down");
				},
				() -> List.of(heading("T1", "C", "08:06:45"))));
		CollectionScheduler scheduler = new CollectionScheduler(
				new ArrivalCollector(() -> rounds.remove().fetch(), fixture.detector, fixture.observations),
				Clock.systemUTC(), true);

		while (!rounds.isEmpty()) {
			scheduler.collect();
		}

		assertEquals(1, fixture.stored().size());
	}

	@Test
	void turnedOffItNeverDownloads() {
		AtomicInteger downloads = new AtomicInteger();
		CollectionScheduler scheduler = new CollectionScheduler(new ArrivalCollector(() -> {
			downloads.incrementAndGet();
			return List.of(heading("T1", "B", "08:06:00"));
		}, fixture.detector, fixture.observations), Clock.systemUTC(), false);

		scheduler.collect();
		scheduler.collect();

		assertEquals(0, downloads.get());
		assertEquals(0, fixture.stored().size());
	}
}
