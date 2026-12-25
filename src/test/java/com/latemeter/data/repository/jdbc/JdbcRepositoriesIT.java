package com.latemeter.data.repository.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.latemeter.data.repository.RepositoryContract;

/**
 * Needs the PostgreSQL from compose.yaml, so it runs only with the it profile:
 * {@code docker compose up -d postgres}, then {@code ./mvnw verify -Pit}. CI runs it against a
 * PostgreSQL container of its own; {@code ./mvnw test} does not run it.
 */
class JdbcRepositoriesIT extends RepositoryContract {

	private static JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void connect() {
		jdbcTemplate = new JdbcTemplate(PostgresTestSchema.connectAndMigrate());
	}

	@Override
	protected Repositories createRepositories() {
		PostgresTestSchema.clear(jdbcTemplate);

		JdbcClient jdbc = JdbcClient.create(jdbcTemplate);
		return new Repositories(new JdbcRouteRepository(jdbc), new JdbcStopRepository(jdbc),
				new JdbcTripRepository(jdbc), new JdbcStopTimeRepository(jdbc),
				new JdbcArrivalObservationRepository(jdbc));
	}

	@Test
	void duplicateObservationLeavesExactlyOneRowInTable() {
		Fixture f = fixture();

		repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 12)));
		repos.observations().save(observation(f.trip(), 0, sofia(16, 1, 15)));

		assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM arrival_observations", Integer.class));
	}
}
