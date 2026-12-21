package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ApiExceptionHandlerTest {

	private final ApiExceptionHandler handler = new ApiExceptionHandler();

	@Test
	void unknownLineOrStopIsNotFound() {
		ResponseEntity<ApiError> line = handler.handle(new ApiException(ErrorCode.UNKNOWN_LINE));
		ResponseEntity<ApiError> stop = handler.handle(new ApiException(ErrorCode.UNKNOWN_STOP));

		assertEquals(HttpStatus.NOT_FOUND, line.getStatusCode());
		assertEquals(new ApiError(ErrorCode.UNKNOWN_LINE, null), line.getBody());
		assertEquals(HttpStatus.NOT_FOUND, stop.getStatusCode());
		assertEquals(new ApiError(ErrorCode.UNKNOWN_STOP, null), stop.getBody());
	}

	@Test
	void wrongParameterOrPeriodIsBadRequestWithTheCode() {
		ResponseEntity<ApiError> parameter = handler.handle(new ApiException(ErrorCode.INVALID_PARAMETER, "from"));
		ResponseEntity<ApiError> period = handler.handle(new ApiException(ErrorCode.INVALID_PERIOD));

		assertEquals(HttpStatus.BAD_REQUEST, parameter.getStatusCode());
		assertEquals(new ApiError(ErrorCode.INVALID_PARAMETER, "from"), parameter.getBody());
		assertEquals(HttpStatus.BAD_REQUEST, period.getStatusCode());
		assertEquals(new ApiError(ErrorCode.INVALID_PERIOD, null), period.getBody());
	}
}
