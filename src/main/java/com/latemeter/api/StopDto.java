package com.latemeter.api;

import com.latemeter.model.Stop;

/**
 * @param id   the key to use in /api/stops/{id}/timetable
 * @param code the code shown at the stop; may be null
 * @param name as published by ЦГМ, not translated
 */
public record StopDto(int id, String code, String name) {

	static StopDto of(Stop stop) {
		return new StopDto(stop.id(), stop.code(), stop.name());
	}
}
