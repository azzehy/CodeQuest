package com.codequest.backend.challenge;

/** Outcome of checking a submitted answer. The explanation is only shown after answering. */
public record ValidationResult(boolean correct, String explanation) {
}
