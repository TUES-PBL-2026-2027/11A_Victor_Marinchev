package com.latemeter.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import com.latemeter.model.LineKey;

/** The latemeter section of application.yml. */
@ConfigurationProperties("latemeter")
public record LateMeterProperties(List<LineKey> trackedLines, ScheduleProperties schedule,
		RealtimeProperties realtime, AnalysisProperties analysis) {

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

	/** @param percentile the cautious mode of the realistic timetable, e.g. 90 */
	public record AnalysisProperties(Double percentile) {
	}
}
