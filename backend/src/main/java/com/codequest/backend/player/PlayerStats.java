package com.codequest.backend.player;

/** Progress numbers for the dashboard. {@code xpIntoLevel} / {@code xpForNextLevel} drive the progress bar. */
public record PlayerStats(
		int xp,
		int level,
		int xpIntoLevel,
		int xpForNextLevel,
		int currentStreak,
		int longestStreak,
		int played,
		int correct) {
}
