package com.latemeter.api;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.latemeter.model.DateRange;
import com.latemeter.service.LineRankingService;

/** Use case 4: the tracked lines from the most to the least punctual. */
@RestController
public class RankingController {

	private final LineRankingService ranking;
	private final Clock clock;

	public RankingController(LineRankingService ranking, Clock clock) {
		this.ranking = ranking;
		this.clock = clock;
	}

	@GetMapping("/api/ranking")
	public RankingDto ranking(@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) {
		DateRange period = RequestParameters.period(from, to, LocalDate.now(clock));
		return new RankingDto(period.from(), period.to(),
				ranking.rank(period).stream().map(RankingDto.Entry::of).toList());
	}
}
