package com.codequest.backend.player;

import java.time.LocalDate;

/**
 * A finished daily attempt, as decided by the server.
 *
 * @param day     the UTC day of the daily event that was played
 * @param points  points earned, already computed by scoring
 * @param correct whether the answer was right
 * @param inTime  false when the attempt timed out; only in-time attempts extend the streak
 */
public record AttemptResult(LocalDate day, int points, boolean correct, boolean inTime) {
}
