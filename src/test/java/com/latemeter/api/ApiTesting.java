package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.function.Executable;

import com.latemeter.model.ServiceTime;

/** Shared by the controller tests, which call the controllers as plain objects. */
final class ApiTesting {

	private ApiTesting() {
	}

	/** Noon in Sofia on the given date, as the Clock bean would show it. */
	static Clock noonOn(LocalDate date) {
		return Clock.fixed(ServiceTime.parse("12:00:00").toInstant(date), ServiceTime.SOFIA);
	}

	static void assertError(ErrorCode code, String parameter, Executable call) {
		ApiException e = assertThrows(ApiException.class, call);
		assertEquals(code, e.code());
		assertEquals(parameter, e.parameter());
	}
}
