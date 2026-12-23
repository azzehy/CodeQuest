package com.codequest.backend.challenge;

import tools.jackson.databind.JsonNode;

public record ChallengeInput(String title, String category, Difficulty difficulty, ChallengeType type,
		JsonNode content) {
}
