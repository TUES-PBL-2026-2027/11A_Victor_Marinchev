package com.latemeter.api;

/** How careful the realistic timetable is; the controller turns it into a DelayEstimator. */
public enum EstimateMode {
	/** The typical case. */
	MEDIAN,
	/** "On time in 9 out of 10 cases", with the percentile from the configuration. */
	PERCENTILE
}
