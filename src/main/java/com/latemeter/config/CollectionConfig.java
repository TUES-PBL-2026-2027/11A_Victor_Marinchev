package com.latemeter.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.latemeter.data.feed.GtfsRealtimeClient;
import com.latemeter.data.feed.GtfsRealtimeFeedAdapter;
import com.latemeter.data.feed.RealtimeFeed;
import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.data.repository.RouteRepository;
import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.service.ArrivalCollector;
import com.latemeter.service.ArrivalDetector;
import com.latemeter.service.RecordingService;

/** Creates the objects that collect the arrivals from the real-time data. */
@Configuration(proxyBeanMethods = false)
public class CollectionConfig {

	/** In the demo, DemoConfig gives a RecordedFeed instead. */
	@Bean
	@Profile("!demo")
	RealtimeFeed realtimeFeed(LateMeterProperties properties) {
		return new GtfsRealtimeFeedAdapter(new GtfsRealtimeClient(properties.realtime().source()));
	}

	@Bean
	ArrivalDetector arrivalDetector(LateMeterProperties properties, RouteRepository routes, TripRepository trips,
			StopTimeRepository stopTimes, StopRepository stops) {
		return new ArrivalDetector(properties.trackedLines(), routes, trips, stopTimes, stops);
	}

	/** @param recording present only with latemeter.record.enabled=true, see RecordingConfig */
	@Bean
	ArrivalCollector arrivalCollector(RealtimeFeed feed, ArrivalDetector detector,
			ArrivalObservationRepository observations, Optional<RecordingService> recording) {
		return new ArrivalCollector(feed, detector, observations, recording);
	}
}
