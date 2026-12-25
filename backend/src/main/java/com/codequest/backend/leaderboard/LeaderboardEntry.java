package com.codequest.backend.leaderboard;

/** One row. Equal scores share a rank. {@code level} is only set on the all-time board. */
public record LeaderboardEntry(int rank, String username, int score, Integer level, boolean you) {
}
