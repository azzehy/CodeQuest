package com.codequest.backend.challenge;

public class ChallengeNotFoundException extends RuntimeException {

	public ChallengeNotFoundException() {
		super("Challenge not found");
	}
}
