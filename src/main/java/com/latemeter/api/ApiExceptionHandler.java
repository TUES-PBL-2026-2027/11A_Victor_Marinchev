package com.latemeter.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ApiError> handle(ApiException e) {
		return ResponseEntity.status(e.code().status()).body(new ApiError(e.code(), e.parameter()));
	}

	/**
	 * A path that no controller has ends at the static files, which find nothing. Under /api/ the
	 * answer is our code, as every other API error; elsewhere Spring's own 404 stays.
	 *
	 * @throws NoResourceFoundException outside /api/, so that the next resolver answers it
	 */
	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiError> handle(NoResourceFoundException e, HttpServletRequest request)
			throws NoResourceFoundException {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		if (!path.equals("/api") && !path.startsWith("/api/")) {
			throw e;
		}
		return handle(new ApiException(ErrorCode.UNKNOWN_PATH));
	}
}
