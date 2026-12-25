package com.latemeter.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.ByteArrayResource;

import com.latemeter.config.LateMeterProperties.AnalysisProperties;
import com.latemeter.config.LateMeterProperties.CollectionProperties;
import com.latemeter.config.LateMeterProperties.RealtimeProperties;
import com.latemeter.config.LateMeterProperties.RecordProperties;
import com.latemeter.config.LateMeterProperties.ScheduleProperties;
import com.latemeter.model.LineKey;
import com.latemeter.model.VehicleType;

class LateMeterPropertiesTest {

	@TempDir
	private Path folder;

	@Test
	void collectionIsOnWhenTheSettingIsMissing() {
		// A boolean left out of a record would be false and silently stop the collection.
		assertTrue(bind(Map.of()).collection().enabled());
	}

	@Test
	void collectionCanBeTurnedOff() {
		assertFalse(bind(Map.of("latemeter.collection.enabled", "false")).collection().enabled());
	}

	@Test
	void recordingRefusesToStartWithoutTheCollection() {
		LateMeterProperties properties = new LateMeterProperties(List.of(new LineKey("20", VehicleType.TRAM)),
				new ScheduleProperties(new ByteArrayResource(new byte[0])),
				new RealtimeProperties(new ByteArrayResource(new byte[0])), new CollectionProperties(false),
				new AnalysisProperties(90.0), new RecordProperties(true, folder), null);

		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> new RecordingConfig().snapshotRecorder(properties));

		assertTrue(error.getMessage().contains("latemeter.collection.enabled"), error.getMessage());
	}

	private static LateMeterProperties bind(Map<String, String> settings) {
		Map<String, String> all = new HashMap<>(Map.of(
				"latemeter.tracked-lines[0].number", "20",
				"latemeter.tracked-lines[0].type", "TRAM",
				"latemeter.schedule.source", "file:gtfs.zip",
				"latemeter.realtime.source", "file:positions.pb",
				"latemeter.analysis.percentile", "90"));
		all.putAll(settings);
		LateMeterProperties properties = new Binder(new MapConfigurationPropertySource(all))
				.bind("latemeter", LateMeterProperties.class)
				.get();
		assertEquals(List.of(new LineKey("20", VehicleType.TRAM)), properties.trackedLines());
		return properties;
	}
}
