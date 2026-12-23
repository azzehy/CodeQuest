package com.codequest.backend.daily;

public class NoChallengeAvailableException extends RuntimeException {

	public NoChallengeAvailableException() {
		super("No challenge is available today. Check back later.");
	}
}
