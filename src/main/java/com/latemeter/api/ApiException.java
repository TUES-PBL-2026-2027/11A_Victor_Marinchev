package com.latemeter.api;

import java.util.Objects;

/** Thrown by the controllers; ApiExceptionHandler turns it into an ApiError. */
public class ApiException extends RuntimeException {

	private final ErrorCode code;
	private final String parameter;

	/** @param parameter the name of the wrong query parameter, or null */
	public ApiException(ErrorCode code, String parameter) {
		super(parameter == null ? code.name() : code + " (" + parameter + ")");
		this.code = Objects.requireNonNull(code, "code");
		this.parameter = parameter;
	}

	public ApiException(ErrorCode code) {
		this(code, null);
	}

	public ErrorCode code() {
		return code;
	}

	public String parameter() {
		return parameter;
	}
}
