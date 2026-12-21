package com.latemeter.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ApiError> handle(ApiException e) {
		return ResponseEntity.status(e.code().status()).body(new ApiError(e.code(), e.parameter()));
	}
}
