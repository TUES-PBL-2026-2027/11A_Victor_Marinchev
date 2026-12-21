package com.latemeter.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.support.TransactionOperations;

import com.latemeter.data.feed.GtfsZipScheduleSource;
import com.latemeter.data.feed.ScheduleSource;
import com.latemeter.data.repository.RouteRepository;
import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.model.ServiceTime;
import com.latemeter.service.ScheduleImportService;
import com.latemeter.service.ScheduleSelector;

/** Creates the objects that need settings, so that the other layers do not depend on config. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(LateMeterProperties.class)
public class ScheduleImportConfig {

	/** In the demo, DemoConfig gives a clock fixed at the end of the recording. */
	@Bean
	@Profile("!demo")
	Clock clock() {
		return Clock.system(ServiceTime.SOFIA);
	}

	@Bean
	@Profile("!demo")
	ScheduleSource scheduleSource(LateMeterProperties properties) {
		return new GtfsZipScheduleSource(properties.schedule().source());
	}

	/** In the demo, DemoConfig gives one for the days of the recording. */
	@Bean
	@Profile("!demo")
	ScheduleSelector scheduleSelector(LateMeterProperties properties, Clock clock) {
		return new ScheduleSelector(properties.trackedLines(), clock);
	}

	@Bean
	ScheduleImportService scheduleImportService(ScheduleSource source, ScheduleSelector selector,
			RouteRepository routes, StopRepository stops, TripRepository trips, StopTimeRepository stopTimes,
			TransactionOperations transaction) {
		return new ScheduleImportService(source, selector, routes, stops, trips, stopTimes, transaction);
	}
}
