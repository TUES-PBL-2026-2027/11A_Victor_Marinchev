package com.latemeter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.latemeter.data.feed.GtfsZip;
import com.latemeter.data.repository.jdbc.JdbcRouteRepository;
import com.latemeter.data.repository.jdbc.JdbcStopRepository;
import com.latemeter.data.repository.jdbc.JdbcStopTimeRepository;
import com.latemeter.data.repository.jdbc.JdbcTripRepository;
import com.latemeter.data.repository.jdbc.PostgresTestSchema;
import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;
import com.latemeter.model.VehicleType;

/** The in-memory repositories have no transactions, so this needs the real database. */
class ScheduleImportIT {

	private static final int MAX_HEADSIGN_LENGTH = 128;

	private static DataSource dataSource;

	@TempDir
	private Path folder;

	private final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

	@BeforeAll
	static void connect() {
		dataSource = PostgresTestSchema.connectAndMigrate();
	}

	@BeforeEach
	void clearTables() {
		PostgresTestSchema.clear(jdbcTemplate);
	}

	@Test
	void failureInTheMiddleRollsBackTheWholeImport() {
		importSchedule(GtfsZip.small());
		GtfsZip stopsChangeBeforeTripsFail = GtfsZip.small()
				.replace("stops.txt", "НДК", "НДК 2")
				.replace("trips.txt", "604-WEEKEND,A91,WE,ГАРА ИСКЪР",
						"604-WEEKEND,A91,WE," + "x".repeat(MAX_HEADSIGN_LENGTH + 1));

		assertThrows(DataIntegrityViolationException.class, () -> importSchedule(stopsChangeBeforeTripsFail));

		assertEquals("НДК", jdbcTemplate.queryForObject("SELECT name FROM stops WHERE code = '0001'", String.class));
		assertEquals(3, jdbcTemplate.queryForObject("SELECT count(*) FROM trips WHERE active", Integer.class));
	}

	private void importSchedule(GtfsZip zip) {
		JdbcClient jdbc = JdbcClient.create(jdbcTemplate);
		Clock clock = Clock.fixed(ServiceTime.parse("04:30:00").toInstant(LocalDate.of(2026, 12, 17)),
				ServiceTime.SOFIA);
		ScheduleSelector selector = new ScheduleSelector(
				List.of(new LineKey("604", VehicleType.BUS), new LineKey("6", VehicleType.TROLLEYBUS)), clock);
		new ScheduleImportService(GtfsZip.sourceOf(zip.writeTo(folder.resolve("gtfs.zip"))), selector,
				new JdbcRouteRepository(jdbc), new JdbcStopRepository(jdbc), new JdbcTripRepository(jdbc),
				new JdbcStopTimeRepository(jdbc), new TransactionTemplate(new JdbcTransactionManager(dataSource)),
				new ServiceCalendar())
				.importSchedule();
	}
}
