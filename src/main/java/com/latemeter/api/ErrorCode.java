package com.latemeter.api;

import org.springframework.http.HttpStatus;

/**
 * A code, not a sentence: the page translates it. A wrong part of the path is 404 (no such
 * resource), a wrong query parameter is 400.
 */
public enum ErrorCode {
	UNKNOWN_LINE(HttpStatus.NOT_FOUND),
	UNKNOWN_STOP(HttpStatus.NOT_FOUND),
	/** A path under /api/ that no request of the API has, e.g. /api/nope. */
	UNKNOWN_PATH(HttpStatus.NOT_FOUND),
	INVALID_PARAMETER(HttpStatus.BAD_REQUEST),
	INVALID_PERIOD(HttpStatus.BAD_REQUEST);

	private final HttpStatus status;

	ErrorCode(HttpStatus status) {
		this.status = status;
	}

	public HttpStatus status() {
		return status;
	}
}
