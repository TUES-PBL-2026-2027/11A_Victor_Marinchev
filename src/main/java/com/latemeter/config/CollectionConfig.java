package com.latemeter.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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

/** Creates the objects that collect the arrivals from the real-time data. */
@Configuration(proxyBeanMethods = false)
public class CollectionConfig {

	@Bean
	RealtimeFeed realtimeFeed(LateMeterProperties properties) {
		return new GtfsRealtimeFeedAdapter(new GtfsRealtimeClient(properties.realtime().source()));
	}

	@Bean
	ArrivalDetector arrivalDetector(LateMeterProperties properties, RouteRepository routes, TripRepository trips,
			StopTimeRepository stopTimes, StopRepository stops) {
		return new ArrivalDetector(properties.trackedLines(), routes, trips, stopTimes, stops);
	}

	@Bean
	ArrivalCollector arrivalCollector(RealtimeFeed feed, ArrivalDetector detector,
			ArrivalObservationRepository observations) {
		return new ArrivalCollector(feed, detector, observations);
	}
}
