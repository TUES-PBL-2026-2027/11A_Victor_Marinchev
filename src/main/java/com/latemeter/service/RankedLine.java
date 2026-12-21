package com.latemeter.service;

import java.util.Objects;

import com.latemeter.model.LineKey;

/** @param absoluteDelay the estimate of the delays without their sign */
public record RankedLine(LineKey line, DelayEstimate absoluteDelay) {

	public RankedLine {
		Objects.requireNonNull(line, "line");
		Objects.requireNonNull(absoluteDelay, "absoluteDelay");
	}
}
