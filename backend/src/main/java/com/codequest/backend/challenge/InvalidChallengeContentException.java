package com.codequest.backend.challenge;

import java.util.List;

public class InvalidChallengeContentException extends RuntimeException {

	private final List<String> problems;

	public InvalidChallengeContentException(List<String> problems) {
		super("Invalid challenge content: " + String.join("; ", problems));
		this.problems = List.copyOf(problems);
	}

	public List<String> getProblems() {
		return problems;
	}
}
