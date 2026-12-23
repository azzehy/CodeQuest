package com.codequest.backend.challenge;

import tools.jackson.databind.JsonNode;

/**
 * One implementation per {@link ChallengeType}. Adding a new challenge type means adding a
 * validator; nothing else in the game needs to change.
 */
public interface ChallengeValidator {

	ChallengeType type();

	/** Checks authored content; throws {@link InvalidChallengeContentException} listing every problem. */
	void checkContent(JsonNode content);

	/** The part of the content that may be shown to players before they answer (never the answer). */
	JsonNode publicView(JsonNode content);

	/** Scores a submitted answer against stored content. Never throws for a merely wrong answer. */
	ValidationResult validate(JsonNode content, String submittedAnswer);
}
