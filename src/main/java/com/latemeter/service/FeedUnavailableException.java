package com.latemeter.service;

/**
 * The vehicle positions of this round could not be downloaded or read; the next round may
 * succeed. Thrown instead of the data layer's exception, so that the scheduler knows only service.
 */
public class FeedUnavailableException extends RuntimeException {

	public FeedUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}
}
