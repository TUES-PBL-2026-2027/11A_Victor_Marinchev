package com.latemeter.config;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.GtfsZipScheduleSource;
import com.latemeter.data.feed.RecordedFeed;
import com.latemeter.data.feed.RecordingFiles;
import com.latemeter.data.feed.RecordingReader;
import com.latemeter.data.feed.ScheduleSource;
import com.latemeter.model.DateRange;
import com.latemeter.model.ServiceTime;
import com.latemeter.service.ArrivalCollector;
import com.latemeter.service.DemoReplayService;
import com.latemeter.service.ScheduleSelector;

/**
 * The demo profile: no internet. The timetable, the vehicle positions and "now" all come from
 * a recording; the beans here replace the clock, the timetable source and its window, and the
 * real-time feed.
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

	@Bean
	ScheduleSelector scheduleSelector(LateMeterProperties properties, RecordedFeed recording) {
		return ScheduleSelector.forDays(properties.trackedLines(), importWindow(recording));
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

	/**
	 * The days of the recording, so that the trips of its first days are imported too. It starts
	 * a day earlier: a trip seen at 00:30 may belong to the service of the previous day (24:30).
	 */
	static DateRange importWindow(RecordedFeed recording) {
		LocalDate first = recording.firstDownloadAt().atZone(ServiceTime.SOFIA).toLocalDate();
		LocalDate last = recording.lastDownloadAt().atZone(ServiceTime.SOFIA).toLocalDate();
		return new DateRange(first.minusDays(1), last);
	}
}
