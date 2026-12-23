package com.codequest.backend.challenge;

import java.util.UUID;

import tools.jackson.databind.JsonNode;

/** What a player may see of a challenge: never the correct answer or the explanation. */
public record PlayerChallenge(UUID id, String title, String category, Difficulty difficulty, ChallengeType type,
		JsonNode content) {
}
