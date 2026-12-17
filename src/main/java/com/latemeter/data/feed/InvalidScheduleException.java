package com.latemeter.data.feed;

/** The timetable cannot be used, so an import must stop before it changes anything. */
public class InvalidScheduleException extends RuntimeException {

	public InvalidScheduleException(String message) {
		super(message);
	}

	public InvalidScheduleException(String message, Throwable cause) {
		super(message, cause);
	}
}
