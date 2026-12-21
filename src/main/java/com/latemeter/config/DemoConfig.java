package com.latemeter.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.GtfsZipScheduleSource;
import com.latemeter.data.feed.RecordedFeed;
import com.latemeter.data.feed.RecordingFiles;
import com.latemeter.data.feed.RecordingReader;
import com.latemeter.data.feed.ScheduleSource;
import com.latemeter.model.ServiceTime;
import com.latemeter.service.ArrivalCollector;
import com.latemeter.service.DemoReplayService;

/**
 * The demo profile: no internet. The timetable, the vehicle positions and "now" all come from
 * a recording; the beans here replace the clock, the timetable source and the real-time feed.
 */
@Configuration(proxyBeanMethods = false)
@Profile("demo")
public class DemoConfig {

	@Bean
	RecordingFiles recordingFiles(LateMeterProperties properties) {
		if (properties.record() != null && properties.record().enabled()) {
			throw new IllegalArgumentException("latemeter.record.enabled must be false in the demo: "
					+ "it would record the replay");
		}
		if (properties.demo() == null || properties.demo().recording() == null) {
			throw new IllegalArgumentException("latemeter.demo.recording is missing");
		}
		return RecordingFiles.at(properties.demo().recording());
	}

	/** Also the RealtimeFeed of the collection; the recording is never on in the demo (checked above). */
	@Bean
	RecordedFeed recordedFeed(RecordingFiles files) {
		return new RecordedFeed(new RecordingReader(), files.snapshots());
	}

	@Bean
	Clock clock(RecordedFeed recording) {
		return clockAt(recording);
	}

	@Bean
	ScheduleSource scheduleSource(RecordingFiles files) {
		return new GtfsZipScheduleSource(files.timetable());
	}

	/** The collector is the usual bean; here its RealtimeFeed is the RecordedFeed above. */
	@Bean
	DemoReplayService demoReplayService(RecordedFeed recording, ArrivalCollector collector,
			TransactionOperations transaction) {
		return new DemoReplayService(recording, collector, transaction);
	}

	/** Fixed at the last download, so "today" is the last recorded day. */
	static Clock clockAt(RecordedFeed recording) {
		return Clock.fixed(recording.lastDownloadAt(), ServiceTime.SOFIA);
	}
}
