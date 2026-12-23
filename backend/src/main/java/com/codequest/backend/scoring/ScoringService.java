package com.codequest.backend.scoring;

import java.time.Duration;
import java.time.LocalDate;

import com.codequest.backend.challenge.Difficulty;

/**
 * All scoring rules as pure functions: no clock, no database, no client input. Callers pass in server-measured
 * values, which makes every rule easy to test with a table.
 */
public final class ScoringService {

	/** The fastest possible correct answer earns this share of the base points on top. */
	static final int MAX_SPEED_BONUS_PERCENT = 50;

	/** XP needed per level grows quadratically: level n starts at {@code 100 * (n - 1)^2} XP. */
	private static final int XP_UNIT = 100;

	private ScoringService() {
	}

	/** What a single attempt earned. */
	public record Score(int base, int speedBonus) {
		public int total() {
			return base + speedBonus;
		}
	}

	public static int basePoints(Difficulty difficulty) {
		return switch (difficulty) {
			case EASY -> 100;
			case MEDIUM -> 200;
			case HARD -> 300;
		};
	}

	/**
	 * Wrong or timed-out attempts earn nothing. A correct one earns the base points plus a bonus that shrinks
	 * linearly from {@link #MAX_SPEED_BONUS_PERCENT} percent (instant) to zero (at the time limit).
	 */
	public static Score score(Difficulty difficulty, boolean correct, Duration elapsed, Duration limit) {
		if (!correct) {
			return new Score(0, 0);
		}
		int base = basePoints(difficulty);
		return new Score(base, speedBonus(base, elapsed, limit));
	}

	static int speedBonus(int base, Duration elapsed, Duration limit) {
		long limitMillis = limit.toMillis();
		if (limitMillis <= 0) {
			return 0;
		}
		long remaining = Math.min(limitMillis, Math.max(0, limitMillis - elapsed.toMillis()));
		return (int) (base * (long) MAX_SPEED_BONUS_PERCENT * remaining / (100L * limitMillis));
	}

	// ---- levels ----

	public static int levelFor(int xp) {
		long safeXp = Math.max(0, xp);
		long n = (long) Math.sqrt(safeXp / (double) XP_UNIT);
		// Correct any floating point error at exact boundaries, in long arithmetic so it cannot overflow.
		while (startOf(n + 2) <= safeXp) {
			n++;
		}
		while (n > 0 && startOf(n + 1) > safeXp) {
			n--;
		}
		return (int) n + 1;
	}

	private static long startOf(long level) {
		long steps = Math.max(0, level - 1);
		return XP_UNIT * steps * steps;
	}

	/** Total XP at which the given level begins. */
	public static int xpForLevel(int level) {
		return (int) Math.min(Integer.MAX_VALUE, startOf(level));
	}

	// ---- streaks ----

	/**
	 * The stored streak after the player completes the daily for {@code playedOn} (the event's UTC day). Playing
	 * on the day after the last one extends it, missing a day restarts it at 1, and a day that is not newer than
	 * the last one changes nothing.
	 */
	public static int nextStreak(int stored, LocalDate lastPlayed, LocalDate playedOn) {
		if (lastPlayed == null) {
			return 1;
		}
		if (!playedOn.isAfter(lastPlayed)) {
			return stored;
		}
		return playedOn.equals(lastPlayed.plusDays(1)) ? stored + 1 : 1;
	}

	/**
	 * The streak to show on {@code today}: it is still alive if the player played today or yesterday, and is
	 * gone once a whole UTC day has passed without a game.
	 */
	public static int activeStreak(int stored, LocalDate lastPlayed, LocalDate today) {
		if (lastPlayed == null || lastPlayed.isBefore(today.minusDays(1))) {
			return 0;
		}
		return stored;
	}
}
