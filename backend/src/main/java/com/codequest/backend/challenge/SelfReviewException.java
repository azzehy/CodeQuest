package com.codequest.backend.challenge;

public class SelfReviewException extends RuntimeException {

	public SelfReviewException() {
		super("A challenge must be reviewed by someone other than its author");
	}
}
