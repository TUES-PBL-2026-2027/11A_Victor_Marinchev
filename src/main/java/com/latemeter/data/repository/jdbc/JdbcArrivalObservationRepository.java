package com.latemeter.data.repository.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.latemeter.data.repository.ArrivalObservationRepository;
import com.latemeter.model.ArrivalObservation;
import com.latemeter.model.LineKey;
import com.latemeter.model.ServiceTime;

/**
 * The queries return only raw values: the real moment and the scheduled time from
 * stop_times. The delay is computed in {@link ArrivalObservation#delay()}, not here.
 */
@Repository
public class JdbcArrivalObservationRepository implements ArrivalObservationRepository {

	private static final String SELECT_WITH_SCHEDULE = """
			SELECT o.id, o.trip_id, o.stop_sequence, o.service_date, o.actual_arrival,
			       st.scheduled_arrival_sec
			FROM arrival_observations o
			JOIN stop_times st ON st.trip_id = o.trip_id AND st.stop_sequence = o.stop_sequence
			""";

	private static final String ORDER = " ORDER BY o.service_date, o.trip_id, o.stop_sequence";

	private final JdbcClient jdbc;

	public JdbcArrivalObservationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean save(ArrivalObservation observation) {
		// The unique constraint (trip_id, stop_sequence, service_date) guards against
		// duplicates; ON CONFLICT DO NOTHING skips them without an error.
		int inserted = jdbc.sql("""
				INSERT INTO arrival_observations (trip_id, stop_sequence, service_date, actual_arrival)
				VALUES (:tripId, :stopSequence, :serviceDate, :actualArrival)
				ON CONFLICT (trip_id, stop_sequence, service_date) DO NOTHING
				""")
				.param("tripId", observation.tripId())
				.param("stopSequence", observation.stopSequence())
				.param("serviceDate", observation.serviceDate())
				.param("actualArrival", OffsetDateTime.ofInstant(observation.actualArrival(), ZoneOffset.UTC))
				.update();
		return inserted == 1;
	}

	@Override
	public List<ArrivalObservation> findByLine(LineKey line, LocalDate from, LocalDate to) {
		return jdbc.sql(SELECT_WITH_SCHEDULE + """
				JOIN trips t ON t.id = o.trip_id
				JOIN routes r ON r.id = t.route_id
				WHERE r.short_name = :number AND r.vehicle_type = :vehicleType
				  AND o.service_date BETWEEN :from AND :to
				""" + ORDER)
				.param("number", line.number())
				.param("vehicleType", line.type().name())
				.param("from", from)
				.param("to", to)
				.query(JdbcArrivalObservationRepository::mapObservation)
				.list();
	}

	@Override
	public List<ArrivalObservation> findByStop(int stopId, LocalDate from, LocalDate to) {
		return jdbc.sql(SELECT_WITH_SCHEDULE + """
				WHERE st.stop_id = :stopId
				  AND o.service_date BETWEEN :from AND :to
				""" + ORDER)
				.param("stopId", stopId)
				.param("from", from)
				.param("to", to)
				.query(JdbcArrivalObservationRepository::mapObservation)
				.list();
	}

	@Override
	public List<ArrivalObservation> findByTrips(Set<Integer> tripIds, LocalDate from, LocalDate to) {
		return jdbc.sql(SELECT_WITH_SCHEDULE + """
				WHERE o.trip_id = ANY(:tripIds)
				  AND o.service_date BETWEEN :from AND :to
				""" + ORDER)
				.param("tripIds", tripIds.toArray(Integer[]::new))
				.param("from", from)
				.param("to", to)
				.query(JdbcArrivalObservationRepository::mapObservation)
				.list();
	}

	private static ArrivalObservation mapObservation(ResultSet rs, int rowNum) throws SQLException {
		return new ArrivalObservation(rs.getLong("id"), rs.getInt("trip_id"), rs.getInt("stop_sequence"),
				rs.getObject("service_date", LocalDate.class),
				new ServiceTime(rs.getInt("scheduled_arrival_sec")),
				rs.getObject("actual_arrival", OffsetDateTime.class).toInstant());
	}
}
