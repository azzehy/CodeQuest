package com.codequest.backend.challenge;

/**
 * Outcome of checking a submitted answer. {@code correctAnswer} (option index, or expected output) and
 * {@code explanation} must only be shown once the attempt is over.
 */
public record ValidationResult(boolean correct, String correctAnswer, String explanation) {
}
