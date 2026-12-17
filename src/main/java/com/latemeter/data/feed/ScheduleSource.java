package com.latemeter.data.feed;

public interface ScheduleSource {

	/**
	 * @return the current timetable; the caller must close it
	 * @throws InvalidScheduleException if it cannot be downloaded or opened
	 */
	Schedule open();
}
