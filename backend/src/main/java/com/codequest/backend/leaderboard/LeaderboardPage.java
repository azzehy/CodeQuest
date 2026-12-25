package com.codequest.backend.leaderboard;

import java.time.LocalDate;
import java.util.List;

/**
 * @param date the UTC day, for the daily board only
 * @param me   the caller's own position, or null if they are not on this board
 */
public record LeaderboardPage(String scope, LocalDate date, int page, int size, long total,
		List<LeaderboardEntry> entries, MyRank me) {
}
