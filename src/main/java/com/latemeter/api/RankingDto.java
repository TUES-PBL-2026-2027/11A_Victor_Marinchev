package com.latemeter.api;

import java.time.LocalDate;
import java.util.List;

import com.latemeter.service.EstimateStatus;
import com.latemeter.service.RankedLine;

/**
 * Use case 4. The period is the one used, also when it came from the defaults.
 *
 * @param lines from the most to the least punctual; NOT_ENOUGH_DATA last
 */
public record RankingDto(LocalDate from, LocalDate to, List<Entry> lines) {

	/** @param delaySeconds the median of the delays without their sign; null with NOT_ENOUGH_DATA */
	public record Entry(LineDto line, EstimateStatus status, int observations, Long delaySeconds) {

		static Entry of(RankedLine ranked) {
			return new Entry(LineDto.of(ranked.line()), ranked.absoluteDelay().status(),
					ranked.absoluteDelay().observations(), Formats.seconds(ranked.absoluteDelay().delay()));
		}
	}
}
