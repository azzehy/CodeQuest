package com.codequest.backend.daily;

/** The request does not fit the player's or the event's current state (already answered, not started, ...). */
public class DailyStateException extends RuntimeException {

	public DailyStateException(String message) {
		super(message);
	}
}
