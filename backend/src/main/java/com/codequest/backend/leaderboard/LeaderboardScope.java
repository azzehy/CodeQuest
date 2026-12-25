package com.codequest.backend.leaderboard;

import java.util.Locale;

public enum LeaderboardScope {
	DAILY, ALL_TIME;

	/** Accepts {@code daily} and {@code all-time} (any case); anything else is rejected. */
	public static LeaderboardScope parse(String value) {
		if (value == null) {
			throw new InvalidLeaderboardQueryException("scope is required: daily or all-time");
		}
		return switch (value.toLowerCase(Locale.ROOT)) {
			case "daily" -> DAILY;
			case "all-time" -> ALL_TIME;
			default -> throw new InvalidLeaderboardQueryException("scope must be daily or all-time");
		};
	}
}
