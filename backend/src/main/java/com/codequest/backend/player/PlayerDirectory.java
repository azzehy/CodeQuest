package com.codequest.backend.player;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only list of registered players for admins, newest first, with optional search by name or e-mail. */
@Service
public class PlayerDirectory {

	static final int MAX_SIZE = 100;
	static final int MAX_QUERY_LENGTH = 100;

	private final JdbcClient jdbc;

	PlayerDirectory(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional(readOnly = true)
	public PlayerPage search(String query, int page, int size) {
		int safePage = Math.max(page, 0);
		int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
		String pattern = likePattern(query);

		long total = jdbc.sql("""
				select count(*) from player p
				where p.username ilike :pattern escape '\\' or p.email ilike :pattern escape '\\'""")
				.param("pattern", pattern).query(Long.class).single();

		List<PlayerAdminView> items = jdbc.sql("""
				select p.id, p.username, p.email, p.role, p.created_at,
				       coalesce(g.xp, 0) as xp, coalesce(g.level, 1) as level,
				       coalesce(g.current_streak, 0) as current_streak,
				       coalesce(g.played_count, 0) as played, g.last_streak_date
				from player p left join player_progress g on g.player_id = p.id
				where p.username ilike :pattern escape '\\' or p.email ilike :pattern escape '\\'
				order by p.created_at desc, p.id
				limit :limit offset :offset""")
				.param("pattern", pattern).param("limit", safeSize).param("offset", (long) safePage * safeSize)
				.query(PlayerDirectory::map).list();

		return new PlayerPage(items, safePage, safeSize, total);
	}

	/** Turns the search text into a contains-pattern, so a typed % or _ is matched literally. */
	static String likePattern(String query) {
		String q = query == null ? "" : query.trim();
		if (q.length() > MAX_QUERY_LENGTH) {
			q = q.substring(0, MAX_QUERY_LENGTH);
		}
		return "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
	}

	private static PlayerAdminView map(ResultSet rs, int row) throws SQLException {
		return new PlayerAdminView(
				rs.getObject("id", UUID.class),
				rs.getString("username"),
				rs.getString("email"),
				Role.valueOf(rs.getString("role")),
				rs.getObject("created_at", OffsetDateTime.class).toInstant(),
				rs.getInt("xp"),
				rs.getInt("level"),
				rs.getInt("current_streak"),
				rs.getInt("played"),
				rs.getObject("last_streak_date", LocalDate.class));
	}
}
