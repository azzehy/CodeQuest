package com.codequest.backend.challenge;

/** DRAFT -> REVIEWED -> PUBLISHED -> RETIRED. A reviewed challenge can be sent back to DRAFT. */
public enum ChallengeStatus {
	DRAFT,
	REVIEWED,
	PUBLISHED,
	RETIRED
}
