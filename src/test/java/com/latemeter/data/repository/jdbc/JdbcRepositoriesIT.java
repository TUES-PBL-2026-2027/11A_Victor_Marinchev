package com.latemeter.data.repository.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.TimeZone;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.latemeter.data.repository.RepositoryContract;
import com.latemeter.model.ServiceTime;

/**
 * Needs the PostgreSQL from compose.yaml, so it runs only with the it profile:
 * {@code docker compose up -d}, then {@code ./mvnw verify -Pit}. CI and
 * {@code ./mvnw test} do not run it.
 *
 * It works in a separate schema, latemeter_it, created by Flyway, so the data
 * collected in the public schema is not touched.
 */
class JdbcRepositoriesIT extends RepositoryContract {

	private static final String SCHEMA = "latemeter_it";

	private static JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void connectAndMigrate() {
		// As in main(): otherwise the driver sends the machine's zone (e.g. Europe/Kiev) and PostgreSQL rejects it.
		TimeZone.setDefault(TimeZone.getTimeZone(ServiceTime.SOFIA));

		Properties env = loadEnv();
		String url = "jdbc:postgresql://localhost:5432/" + env.getProperty("POSTGRES_DB", "latemeter")
				+ "?currentSchema=" + SCHEMA;
		String password = env.getProperty("POSTGRES_PASSWORD");
		if (password == null) {
			throw new IllegalStateException("POSTGRES_PASSWORD is missing: copy .env.example to .env");
		}
		DriverManagerDataSource dataSource = new DriverManagerDataSource(url,
				env.getProperty("POSTGRES_USER", "latemeter"), password);
		try {
			Flyway.configure()
					.dataSource(dataSource)
					.schemas(SCHEMA)
					.locations("classpath:db/migration")
					.load()
					.migrate();
		}
		catch (RuntimeException e) {
			throw new IllegalStateException(
					"Cannot connect to PostgreSQL on localhost:5432. Start the database with: docker compose up -d", e);
		}
		jdbcTemplate = new JdbcTemplate(dataSource);
	}

	@Override
	protected Repositories createRepositories() {
		// Safety check: only the test schema is ever cleared, never public.
		assertEquals(SCHEMA, jdbcTemplate.queryForObject("SELECT current_schema()", String.class));
		jdbcTemplate.execute("TRUNCATE " + SCHEMA + ".arrival_observations, " + SCHEMA + ".stop_times, "
				+ SCHEMA + ".trips, " + SCHEMA + ".stops, " + SCHEMA + ".routes RESTART IDENTITY");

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

	/** Environment variables take precedence over .env, as in application.yml. */
	private static Properties loadEnv() {
		Properties env = new Properties();
		Path file = Path.of(".env");
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				env.load(reader);
			}
			catch (IOException e) {
				throw new IllegalStateException("Cannot read " + file.toAbsolutePath(), e);
			}
		}
		for (String key : new String[] { "POSTGRES_DB", "POSTGRES_USER", "POSTGRES_PASSWORD" }) {
			String value = System.getenv(key);
			if (value != null) {
				env.setProperty(key, value);
			}
		}
		return env;
	}
}
