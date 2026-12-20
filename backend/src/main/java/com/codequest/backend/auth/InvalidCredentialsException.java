package com.codequest.backend.auth;

/** Deliberately generic: never reveals whether the login or the password was wrong. */
public class InvalidCredentialsException extends RuntimeException {

	public InvalidCredentialsException() {
		super("Invalid credentials");
	}
}
