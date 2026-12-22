package com.codequest.backend.challenge;

import java.time.Instant;
import java.util.UUID;

public record ChallengeSummary(UUID id, String title, String category, Difficulty difficulty, ChallengeType type,
		ChallengeStatus status, UUID authorId, Instant createdAt, Instant updatedAt) {
}
