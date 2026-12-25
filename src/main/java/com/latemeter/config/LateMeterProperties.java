package com.latemeter.config;

import java.nio.file.Path;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;

import com.latemeter.model.LineKey;

/** The latemeter section of application.yml. */
@ConfigurationProperties("latemeter")
public record LateMeterProperties(List<LineKey> trackedLines, ScheduleProperties schedule,
		RealtimeProperties realtime, @DefaultValue CollectionProperties collection, AnalysisProperties analysis,
		RecordProperties record, DemoProperties demo) {

	public LateMeterProperties {
		if (trackedLines == null || trackedLines.isEmpty()) {
			throw new IllegalArgumentException("latemeter.tracked-lines must have at least one line");
		}
		if (schedule == null || schedule.source() == null) {
			throw new IllegalArgumentException("latemeter.schedule.source is missing");
		}
		if (realtime == null || realtime.source() == null) {
			throw new IllegalArgumentException("latemeter.realtime.source is missing");
		}
		if (analysis == null || analysis.percentile() == null) {
			throw new IllegalArgumentException("latemeter.analysis.percentile is missing");
		}
	}

	/** @param source a web address, or a local file written as file:path/to/gtfs.zip */
	public record ScheduleProperties(Resource source) {
	}

	/** @param source the web address of the vehicle positions, or a local file with one download */
	public record RealtimeProperties(Resource source) {
	}

	/** @param enabled false: this instance only serves the page and the API, without collecting */
	public record CollectionProperties(@DefaultValue("true") boolean enabled) {
	}

	/** @param percentile the cautious mode of the realistic timetable, e.g. 90 */
	public record AnalysisProperties(Double percentile) {
	}

	/**
	 * @param enabled   true: the collection also records vehicle positions and timetables for the demo
	 * @param directory where they are written
	 */
	public record RecordProperties(boolean enabled, Path directory) {
	}

	/** @param recording the folder the demo profile replays, e.g. classpath:demo/ or file:recordings/ */
	public record DemoProperties(String recording) {
	}
}
