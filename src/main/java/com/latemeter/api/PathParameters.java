package com.latemeter.api;

import com.latemeter.model.LineKey;
import com.latemeter.service.TrackedLines;

/** Reads the parts of the path; a wrong one is "no such …" (404), as for any unknown address. */
final class PathParameters {

	private PathParameters() {
	}

	/** @param type e.g. TRAM; case ignored */
	static LineKey line(TrackedLines trackedLines, String type, String number) {
		return trackedLines.find(type, number).orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_LINE));
	}
}
