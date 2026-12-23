package com.codequest.backend.daily;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Plain SQL for the daily game. Every insert that can race uses ON CONFLICT DO NOTHING and reports whether
 * it won, so a lost race never aborts the surrounding transaction.
 */
@Repository
class DailyRepository {

	record EventRow(UUID id, LocalDate date, UUID challengeId) {
	}

	record SessionRow(UUID id, UUID playerId, UUID eventId, UUID challengeId, Instant startedAt, Instant expiresAt) {
	}

	record AnswerRow(UUID sessionId, String submittedAnswer, boolean correct, boolean timedOut, int points) {
	}

	private static final String EVENT_SELECT = """
			select e.id, e.event_date, c.challenge_id
			from daily_event e join daily_event_challenge c on c.event_id = e.id and c.position = 0
			""";

	private final JdbcClient jdbc;

	DailyRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		return rs.getObject(column, OffsetDateTime.class).toInstant();
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

	private static EventRow event(ResultSet rs, int row) throws SQLException {
		return new EventRow(rs.getObject("id", UUID.class), rs.getObject("event_date", LocalDate.class),
				rs.getObject("challenge_id", UUID.class));
	}

	private static SessionRow session(ResultSet rs, int row) throws SQLException {
		return new SessionRow(rs.getObject("id", UUID.class), rs.getObject("player_id", UUID.class),
				rs.getObject("event_id", UUID.class), rs.getObject("challenge_id", UUID.class),
				instant(rs, "started_at"), instant(rs, "expires_at"));
	}

	// ---- events ----

	Optional<EventRow> findEventByDate(LocalDate date) {
		return jdbc.sql(EVENT_SELECT + " where e.event_date = :date").param("date", date)
				.query(DailyRepository::event).optional();
	}

	Optional<EventRow> findEventById(UUID id) {
		return jdbc.sql(EVENT_SELECT + " where e.id = :id").param("id", id).query(DailyRepository::event).optional();
	}

	List<EventRow> findEvents(LocalDate from, LocalDate to) {
		return jdbc.sql(EVENT_SELECT + " where e.event_date between :from and :to order by e.event_date")
				.param("from", from).param("to", to).query(DailyRepository::event).list();
	}

	/** Returns true if this call created the event (and therefore its challenge link). */
	boolean insertEvent(UUID id, LocalDate date, UUID challengeId) {
		int inserted = jdbc.sql("""
				insert into daily_event (id, event_date) values (:id, :date)
				on conflict (event_date) do nothing
				""").param("id", id).param("date", date).update();
		if (inserted == 0) {
			return false;
		}
		jdbc.sql("insert into daily_event_challenge (event_id, challenge_id, position) values (:e, :c, 0)")
				.param("e", id).param("c", challengeId).update();
		return true;
	}

	void replaceChallenge(UUID eventId, UUID challengeId) {
		jdbc.sql("update daily_event_challenge set challenge_id = :c where event_id = :e and position = 0")
				.param("c", challengeId).param("e", eventId).update();
	}

	/** Most recent day each challenge was used, for picking something fresh. */
	Map<UUID, LocalDate> lastUsedDates() {
		return jdbc.sql("""
				select c.challenge_id, max(e.event_date) as last_used
				from daily_event_challenge c join daily_event e on e.id = c.event_id
				group by c.challenge_id
				""").query((rs, row) -> Map.entry(rs.getObject("challenge_id", UUID.class),
						rs.getObject("last_used", LocalDate.class)))
				.list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	// ---- sessions ----

	Optional<SessionRow> findSession(UUID playerId, UUID eventId) {
		return jdbc.sql("select * from game_session where player_id = :p and event_id = :e")
				.param("p", playerId).param("e", eventId).query(DailyRepository::session).optional();
	}

	/** The player's newest session that has no answer yet, whichever day it belongs to. */
	Optional<SessionRow> findOpenSession(UUID playerId) {
		return jdbc.sql("""
				select s.* from game_session s
				where s.player_id = :p and not exists (select 1 from player_answer a where a.session_id = s.id)
				order by s.started_at desc limit 1
				""").param("p", playerId).query(DailyRepository::session).optional();
	}

	boolean insertSession(SessionRow s) {
		return jdbc.sql("""
				insert into game_session (id, player_id, event_id, challenge_id, started_at, expires_at)
				values (:id, :p, :e, :c, :start, :exp)
				on conflict (player_id, event_id) do nothing
				""").param("id", s.id()).param("p", s.playerId()).param("e", s.eventId())
				.param("c", s.challengeId()).param("start", utc(s.startedAt())).param("exp", utc(s.expiresAt()))
				.update() == 1;
	}

	// ---- answers ----

	Optional<AnswerRow> findAnswer(UUID sessionId) {
		return jdbc.sql("select * from player_answer where session_id = :s").param("s", sessionId)
				.query((rs, row) -> new AnswerRow(rs.getObject("session_id", UUID.class),
						rs.getString("submitted_answer"), rs.getBoolean("correct"), rs.getBoolean("timed_out"),
						rs.getInt("points")))
				.optional();
	}

	/** Returns false when the session already has an answer (a second attempt or a lost race). */
	boolean insertAnswer(UUID sessionId, String submitted, boolean correct, boolean timedOut, int points,
			Instant at) {
		int inserted = jdbc.sql("""
				insert into player_answer (id, session_id, submitted_answer, correct, timed_out, points, submitted_at)
				values (:id, :s, :a, :c, :t, :pts, :at)
				on conflict (session_id) do nothing
				""").param("id", UUID.randomUUID()).param("s", sessionId).param("a", submitted)
				.param("c", correct).param("t", timedOut).param("pts", points).param("at", utc(at)).update();
		if (inserted == 1) {
			jdbc.sql("update game_session set completed_at = :at, score = :pts where id = :s")
					.param("at", utc(at)).param("pts", points).param("s", sessionId).update();
		}
		return inserted == 1;
	}
}
