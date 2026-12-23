package com.codequest.backend.daily;

/** Shown only once the attempt is over. {@code points} is filled in by scoring in M4. */
public record DailyResult(boolean correct, boolean timedOut, int points, String submittedAnswer,
		String correctAnswer, String explanation) {
}
