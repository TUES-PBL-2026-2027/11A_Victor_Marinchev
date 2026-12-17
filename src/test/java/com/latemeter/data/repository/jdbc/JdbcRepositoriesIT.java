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
 * Общите тестове на хранилищата срещу истинския PostgreSQL от compose.yaml.
 * Пуска се само с профила it: {@code docker compose up -d}, после
 * {@code .\mvnw.cmd verify -Pit}. CI и {@code mvnw test} не го пускат.
 *
 * Работи в отделна схема latemeter_it, която Flyway създава сам, така че
 * събраните данни в схемата public не се пипат.
 */
class JdbcRepositoriesIT extends RepositoryContract {

	private static final String SCHEMA = "latemeter_it";

	private static JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void connectAndMigrate() {
		// Като main(): иначе драйверът праща зоната на машината (напр. Europe/Kiev) и PostgreSQL я отказва.
		TimeZone.setDefault(TimeZone.getTimeZone(ServiceTime.SOFIA));

		Properties env = loadEnv();
		String url = "jdbc:postgresql://localhost:5432/" + env.getProperty("POSTGRES_DB", "latemeter")
				+ "?currentSchema=" + SCHEMA;
		String password = env.getProperty("POSTGRES_PASSWORD");
		if (password == null) {
			throw new IllegalStateException("Липсва POSTGRES_PASSWORD: копирай .env.example в .env");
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
					"Няма връзка с PostgreSQL на localhost:5432. Пусни базата с: docker compose up -d", e);
		}
		jdbcTemplate = new JdbcTemplate(dataSource);
	}

	@Override
	protected Repositories createRepositories() {
		// Предпазител: чистим само тестовата схема, никога public.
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

	/** Променливите на средата са с предимство пред .env, както в application.yml. */
	private static Properties loadEnv() {
		Properties env = new Properties();
		Path file = Path.of(".env");
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				env.load(reader);
			}
			catch (IOException e) {
				throw new IllegalStateException("Не може да се прочете " + file.toAbsolutePath(), e);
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
