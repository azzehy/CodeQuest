package com.codequest.backend.player;

/** Thrown when a username or email is already registered. */
public class PlayerConflictException extends RuntimeException {

	public PlayerConflictException(String message) {
		super(message);
	}
}
