package com.latemeter.scheduler;

import java.time.Duration;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.latemeter.service.DemoReplayService;
import com.latemeter.service.DemoReplayService.ReplayReport;

/** In the demo profile: replays the recording once the timetable import at startup has finished. */
@Component
@Profile("demo")
public class DemoReplayRunner {

	private static final Logger log = LoggerFactory.getLogger(DemoReplayRunner.class);

	/** The time is logged to a tenth of a second, e.g. "154.3 s". */
	private static final int MILLIS_PER_TENTH = 100;

	private final DemoReplayService replay;

	public DemoReplayRunner(DemoReplayService replay) {
		this.replay = replay;
	}

	/** ApplicationReadyEvent comes after every ApplicationRunner, so after the import. */
	@EventListener(ApplicationReadyEvent.class)
	public void replayRecording() {
		log.info("Demo: replaying the recording");
		// Not the Clock bean: in the demo it stands still at the end of the recording.
		long start = System.nanoTime();
		ReplayReport report = replay.replay();
		Duration took = Duration.ofNanos(System.nanoTime() - start);
		log.info("Demo ready in {} s: {} downloads, {} vehicle positions on the tracked lines, {} arrivals stored, "
				+ "{} already stored before, {} unknown trips skipped",
				String.format(Locale.ROOT, "%d.%d", took.toSeconds(), took.toMillisPart() / MILLIS_PER_TENTH),
				report.downloads(), report.vehicles(),
				report.recorded(), report.duplicates(), report.unknownTrips());
		if (report.unknownTrips() > 0) {
			log.warn("The demo timetable does not have every recorded trip; their arrivals are missing");
		}
	}
}
