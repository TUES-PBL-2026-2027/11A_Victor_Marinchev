package com.latemeter.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.latemeter.model.ServiceTime;

/** A clock in Sofia that a test moves by hand. */
public final class MutableClock extends Clock {

	private Instant now;

	/** @param time e.g. "10:00:00" on the given day */
	public MutableClock(LocalDate day, String time) {
		set(day, time);
	}

	public void set(LocalDate day, String time) {
		now = ServiceTime.parse(time).toInstant(day);
	}

	public void advance(Duration duration) {
		now = now.plus(duration);
	}

	@Override
	public Instant instant() {
		return now;
	}

	@Override
	public ZoneId getZone() {
		return ServiceTime.SOFIA;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException("The project uses only Sofia time");
	}
}
