package com.codequest.backend.challenge;

import java.time.Instant;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

/** Full authoring view including the answer. Only ever returned to admins. */
public record ChallengeDetail(UUID id, String title, String category, Difficulty difficulty, ChallengeType type,
		ChallengeStatus status, UUID authorId, UUID reviewerId, JsonNode content, Instant createdAt,
		Instant updatedAt, Instant publishedAt) {
}
