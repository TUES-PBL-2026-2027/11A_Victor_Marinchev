package com.latemeter.service;

import java.util.Objects;

import com.latemeter.model.LineKey;

/**
 * @param absoluteDelay the estimate of the delays without their sign
 * @param coverage      how many trip runs and days the observations come from
 */
public record RankedLine(LineKey line, DelayEstimate absoluteDelay, Coverage coverage) {

	public RankedLine {
		Objects.requireNonNull(line, "line");
		Objects.requireNonNull(absoluteDelay, "absoluteDelay");
		Objects.requireNonNull(coverage, "coverage");
	}
}
