package com.codequest.backend.leaderboard;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Read-only SQL over the player and daily tables. A page is an ordered index range scan. The rank of a page's
 * first row is one count of the rows scoring strictly higher; the service derives the other ranks from positions.
 */
@Repository
class LeaderboardRepository {

	record Row(String username, int score, Integer level, UUID playerId) {
	}

	private final JdbcClient jdbc;

	LeaderboardRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	// ---- all-time ----

	long countAllTime() {
		return jdbc.sql("select count(*) from player_progress where xp > 0").query(Long.class).single();
	}

	List<Row> allTimePage(int limit, long offset) {
		return jdbc.sql("""
				select pl.username, p.xp as score, p.level, p.player_id
				from (select player_id, xp, level from player_progress
				      where xp > 0 order by xp desc, player_id limit :limit offset :offset) p
				join player pl on pl.id = p.player_id
				order by p.xp desc, p.player_id
				""").param("limit", limit).param("offset", offset)
				.query((rs, i) -> new Row(rs.getString("username"), rs.getInt("score"), rs.getInt("level"),
						rs.getObject("player_id", UUID.class)))
				.list();
	}

	long countAllTimeAbove(int score) {
		return jdbc.sql("select count(*) from player_progress where xp > :s and xp > 0").param("s", score)
				.query(Long.class).single();
	}

	long countDailyAbove(UUID eventId, int score) {
		return jdbc.sql("""
				select count(*) from game_session
				where event_id = :e and completed_at is not null and score > :s and score > 0
				""").param("e", eventId).param("s", score).query(Long.class).single();
	}

	Optional<MyRankRow> allTimeRankOf(UUID playerId) {
		return jdbc.sql("""
				select p.xp as score, (select count(*) + 1 from player_progress q where q.xp > p.xp and q.xp > 0) as rank
				from player_progress p where p.player_id = :id and p.xp > 0
				""").param("id", playerId)
				.query((rs, i) -> new MyRankRow(rs.getInt("rank"), rs.getInt("score"))).optional();
	}

	// ---- daily ----

	Optional<UUID> eventId(LocalDate date) {
		return jdbc.sql("select id from daily_event where event_date = :d").param("d", date)
				.query(UUID.class).optional();
	}

	long countDaily(UUID eventId) {
		return jdbc.sql("""
				select count(*) from game_session
				where event_id = :e and completed_at is not null and score > 0
				""").param("e", eventId).query(Long.class).single();
	}

	List<Row> dailyPage(UUID eventId, int limit, long offset) {
		return jdbc.sql("""
				select pl.username, s.score, s.player_id
				from (select id, player_id, event_id, score, completed_at from game_session
				      where event_id = :e and completed_at is not null and score > 0
				      order by score desc, completed_at, id limit :limit offset :offset) s
				join player pl on pl.id = s.player_id
				order by s.score desc, s.completed_at, s.id
				""").param("e", eventId).param("limit", limit).param("offset", offset)
				.query((rs, i) -> new Row(rs.getString("username"), rs.getInt("score"), null,
						rs.getObject("player_id", UUID.class)))
				.list();
	}

	Optional<MyRankRow> dailyRankOf(UUID eventId, UUID playerId) {
		return jdbc.sql("""
				select s.score, (select count(*) + 1 from game_session q
				                 where q.event_id = s.event_id and q.completed_at is not null
				                   and q.score > s.score) as rank
				from game_session s
				where s.event_id = :e and s.player_id = :p and s.completed_at is not null and s.score > 0
				""").param("e", eventId).param("p", playerId)
				.query((rs, i) -> new MyRankRow(rs.getInt("rank"), rs.getInt("score"))).optional();
	}

	record MyRankRow(int rank, int score) {
	}
}
