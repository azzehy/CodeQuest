package com.codequest.backend;

import java.time.Duration;
import java.time.LocalDate;
import java.util.stream.Stream;

import com.codequest.backend.challenge.Difficulty;
import com.codequest.backend.scoring.ScoringService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

class ScoringServiceTest {

	@ParameterizedTest(name = "{0} correct={1} after {2}s of {3}s -> {4} points")
	@CsvSource({
			// difficulty, correct, elapsed s, limit s, expected total
			"EASY,   true,   0,   90, 150",
			"EASY,   true,  45,   90, 125",
			"EASY,   true,  90,   90, 100",
			"EASY,   true,  91,   90, 100",
			"EASY,   true, 600,   90, 100",
			"MEDIUM, true,   0,  120, 300",
			"MEDIUM, true,  60,  120, 250",
			"HARD,   true,   0,  180, 450",
			"HARD,   true,  90,  180, 375",
			"HARD,   true, 179,  180, 300",
			"HARD,   true, 150,  180, 325",
			"EASY,   false,  0,   90,   0",
			"HARD,   false, 10,  180,   0",
	})
	void scoresFromDifficultyAndServerTime(Difficulty difficulty, boolean correct, long elapsed, long limit,
			int expected) {
		var score = ScoringService.score(difficulty, correct, Duration.ofSeconds(elapsed), Duration.ofSeconds(limit));
		assertThat(score.total()).isEqualTo(expected);
		assertThat(score.base() + score.speedBonus()).isEqualTo(score.total());
	}

	@Test
	void aNegativeElapsedTimeCannotInflateTheBonus() {
		var score = ScoringService.score(Difficulty.EASY, true, Duration.ofSeconds(-500), Duration.ofSeconds(90));
		assertThat(score.total()).isEqualTo(150);
	}

	@Test
	void aZeroLimitGivesNoBonus() {
		assertThat(ScoringService.score(Difficulty.EASY, true, Duration.ZERO, Duration.ZERO).total()).isEqualTo(100);
	}

	@ParameterizedTest(name = "{0} xp -> level {1}")
	@CsvSource({
			"0, 1", "99, 1", "100, 2", "399, 2", "400, 3", "899, 3", "900, 4", "10000, 11", "2147483647, 4635",
	})
	void levelsGrowQuadratically(int xp, int level) {
		assertThat(ScoringService.levelFor(xp)).isEqualTo(level);
	}

	@Test
	void levelBoundariesAreConsistentWithXpForLevel() {
		for (int level = 1; level < 200; level++) {
			int start = ScoringService.xpForLevel(level);
			assertThat(ScoringService.levelFor(start)).isEqualTo(level);
			assertThat(ScoringService.levelFor(start - 1)).isEqualTo(Math.max(1, level - 1));
		}
	}

	private static final LocalDate D = LocalDate.of(2026, 3, 10);

	static Stream<Arguments> nextStreakCases() {
		return Stream.of(
				// stored, last played, played on, expected
				Arguments.of(0, null, D, 1),
				Arguments.of(5, D.minusDays(1), D, 6),
				Arguments.of(5, D.minusDays(2), D, 1),
				Arguments.of(5, D.minusDays(30), D, 1),
				Arguments.of(5, D, D, 5),
				Arguments.of(5, D.plusDays(1), D, 5),
				// across a month and a year boundary
				Arguments.of(3, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 1), 4),
				Arguments.of(3, LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 1), 4),
				Arguments.of(3, LocalDate.of(2028, 2, 28), LocalDate.of(2028, 3, 1), 1),
				Arguments.of(3, LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 1), 4));
	}

	@ParameterizedTest
	@MethodSource("nextStreakCases")
	void nextStreak(int stored, LocalDate last, LocalDate playedOn, int expected) {
		assertThat(ScoringService.nextStreak(stored, last, playedOn)).isEqualTo(expected);
	}

	static Stream<Arguments> activeStreakCases() {
		return Stream.of(
				// stored, last played, today, expected
				Arguments.of(4, D, D, 4),
				Arguments.of(4, D.minusDays(1), D, 4),
				Arguments.of(4, D.minusDays(2), D, 0),
				Arguments.of(4, D.minusDays(400), D, 0),
				Arguments.of(0, null, D, 0),
				Arguments.of(4, LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 1), 4),
				Arguments.of(4, LocalDate.of(2025, 12, 30), LocalDate.of(2026, 1, 1), 0));
	}

	@ParameterizedTest
	@MethodSource("activeStreakCases")
	void activeStreak(int stored, LocalDate last, LocalDate today, int expected) {
		assertThat(ScoringService.activeStreak(stored, last, today)).isEqualTo(expected);
	}
}
