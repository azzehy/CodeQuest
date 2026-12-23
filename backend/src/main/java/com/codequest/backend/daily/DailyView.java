package com.codequest.backend.daily;

import java.time.LocalDate;

import com.codequest.backend.challenge.ChallengeType;
import com.codequest.backend.challenge.Difficulty;
import tools.jackson.databind.JsonNode;

/**
 * Everything the client may know about today's challenge. Before the player starts, only the
 * category, difficulty, type and time limit are revealed, so the clock cannot be gamed by reading
 * the question for free. {@code challenge} never contains the answer.
 */
public record DailyView(
		LocalDate date,
		DailyState state,
		String category,
		Difficulty difficulty,
		ChallengeType type,
		long timeLimitSeconds,
		Long secondsRemaining,
		String title,
		JsonNode challenge,
		DailyResult result) {
}
