package com.latemeter.config;

import java.nio.file.Path;
import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.latemeter.data.feed.GtfsZipReducer;
import com.latemeter.data.feed.GtfsZipScheduleSource;
import com.latemeter.data.feed.SnapshotRecorder;
import com.latemeter.data.feed.TimetableArchive;
import com.latemeter.service.RecordingService;

/** Only with latemeter.record.enabled=true: the collection also records data for the demo. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("latemeter.record.enabled")
public class RecordingConfig {

	/** Spring calls close() on shutdown, so Ctrl+C finishes the current gzip file properly. */
	@Bean
	SnapshotRecorder snapshotRecorder(LateMeterProperties properties) {
		if (!properties.collection().enabled()) {
			// Otherwise the instance would start and silently record nothing.
			throw new IllegalArgumentException("latemeter.record.enabled needs latemeter.collection.enabled=true: "
					+ "the recording is written by the collection");
		}
		return new SnapshotRecorder(directory(properties));
	}

	@Bean
	TimetableArchive timetableArchive(LateMeterProperties properties) {
		return new TimetableArchive(new GtfsZipScheduleSource(properties.schedule().source()),
				new GtfsZipReducer(properties.trackedLines()), directory(properties));
	}

	@Bean
	RecordingService recordingService(TimetableArchive timetables, SnapshotRecorder recorder, Clock clock) {
		return new RecordingService(timetables, recorder, clock);
	}

	private static Path directory(LateMeterProperties properties) {
		if (properties.record() == null || properties.record().directory() == null) {
			throw new IllegalArgumentException("latemeter.record.directory is missing");
		}
		return properties.record().directory();
	}
}
