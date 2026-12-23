package com.codequest.backend.challenge;

/** The requested workflow step is not allowed from the challenge's current status. */
public class ChallengeStateException extends RuntimeException {

	public ChallengeStateException(String message) {
		super(message);
	}
}
