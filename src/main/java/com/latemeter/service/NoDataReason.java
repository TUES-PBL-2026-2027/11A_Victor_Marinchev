package com.latemeter.service;

/** Why a trip has no arrival at a stop in the period, when the data can tell. */
public enum NoDataReason {

	/** The trip starts here: a trip appears in the feed only after it has left. */
	FIRST_STOP,

	/** The trip ends here: the change to the next stop never comes. */
	LAST_STOP,

	/**
	 * No trip of the line has an arrival here, while this trip has some at the stops just before
	 * and after: the vehicles stop sending their position here for over a minute (НДК).
	 */
	STOP_NOT_MEASURED,

	/** The trip has arrivals at other stops of its route, but not here. */
	MEASURED_ELSEWHERE
}
