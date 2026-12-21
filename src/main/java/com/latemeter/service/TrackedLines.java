package com.latemeter.service;

import java.util.List;
import java.util.Optional;

import com.latemeter.model.LineKey;

/** The lines from application.yml, in their order, so that the API does not depend on config. */
public record TrackedLines(List<LineKey> lines) {

	public TrackedLines {
		lines = List.copyOf(lines);
		if (lines.isEmpty()) {
			throw new IllegalArgumentException("At least one line must be tracked");
		}
	}

	/** Case ignored, so that /lines/tram/20 works as well as /lines/TRAM/20. */
	public Optional<LineKey> find(String type, String number) {
		return lines.stream()
				.filter(line -> line.type().name().equalsIgnoreCase(type) && line.number().equalsIgnoreCase(number))
				.findFirst();
	}
}
