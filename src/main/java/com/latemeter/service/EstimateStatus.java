package com.latemeter.service;

/** A code, not a sentence: the page translates it. */
public enum EstimateStatus {
	OK,
	/**
	 * A value from fewer days than the minimum, shown but marked. Only the realistic timetable
	 * and the history of a trip give it; the other use cases give no value below the minimum.
	 */
	FEW_DATA,
	NOT_ENOUGH_DATA
}
