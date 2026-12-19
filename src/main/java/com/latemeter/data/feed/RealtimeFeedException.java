package com.latemeter.data.feed;

/** This download is lost; the next one may succeed. */
public class RealtimeFeedException extends RuntimeException {

	public RealtimeFeedException(String message, Throwable cause) {
		super(message, cause);
	}
}
