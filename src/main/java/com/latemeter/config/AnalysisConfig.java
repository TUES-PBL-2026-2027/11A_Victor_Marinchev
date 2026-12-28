package com.latemeter.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.data.repository.RouteRepository;
import com.latemeter.data.repository.StopRepository;
import com.latemeter.data.repository.StopTimeRepository;
import com.latemeter.data.repository.TripRepository;
import com.latemeter.service.DelayStatisticsService;
import com.latemeter.service.LineRankingService;
import com.latemeter.service.LineRoutes;
import com.latemeter.service.RealisticScheduleService;
import com.latemeter.service.SegmentDelayService;
import com.latemeter.service.StopService;
import com.latemeter.service.TrackedLines;
import com.latemeter.service.estimation.DelayEstimator;
import com.latemeter.service.estimation.MedianDelayEstimator;
import com.latemeter.service.estimation.PercentileDelayEstimator;

/**
 * Creates the analysis services and the two strategies. The realistic timetable gets its
 * strategy per call; the API (StopController) chooses between these two beans by name.
 */
@Configuration(proxyBeanMethods = false)
public class AnalysisConfig {

	@Bean
	DelayEstimator medianEstimator() {
		return new MedianDelayEstimator();
	}

	/** Created at startup, so that a percentile outside 0–100 stops the application at once. */
	@Bean
	DelayEstimator percentileEstimator(LateMeterProperties properties) {
		return new PercentileDelayEstimator(properties.analysis().percentile());
	}

	@Bean
	DelayStatisticsService delayStatisticsService(ArrivalObservationRepository observations, TripRepository trips,
			@Qualifier("medianEstimator") DelayEstimator median) {
		return new DelayStatisticsService(observations, trips, median);
	}

	@Bean
	RealisticScheduleService realisticScheduleService(StopTimeRepository stopTimes,
			ArrivalObservationRepository observations, TripRepository trips, RouteRepository routes) {
		return new RealisticScheduleService(stopTimes, observations, trips, routes);
	}

	@Bean
	LineRoutes lineRoutes(TripRepository trips, StopTimeRepository stopTimes, StopRepository stops) {
		return new LineRoutes(trips, stopTimes, stops);
	}

	@Bean
	SegmentDelayService segmentDelayService(LineRoutes routes, TripRepository trips, StopTimeRepository stopTimes,
			ArrivalObservationRepository observations, @Qualifier("medianEstimator") DelayEstimator median) {
		return new SegmentDelayService(routes, trips, stopTimes, observations, median);
	}

	@Bean
	TrackedLines trackedLines(LateMeterProperties properties) {
		return new TrackedLines(properties.trackedLines());
	}

	@Bean
	StopService stopService(StopRepository stops) {
		return new StopService(stops);
	}

	@Bean
	LineRankingService lineRankingService(LateMeterProperties properties, ArrivalObservationRepository observations,
			@Qualifier("medianEstimator") DelayEstimator median) {
		return new LineRankingService(properties.trackedLines(), observations, median);
	}
}
