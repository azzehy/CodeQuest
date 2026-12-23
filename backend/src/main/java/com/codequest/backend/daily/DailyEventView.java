package com.codequest.backend.daily;

import java.time.LocalDate;
import java.util.UUID;

import com.codequest.backend.challenge.Difficulty;

/** Admin view of a scheduled day. */
public record DailyEventView(LocalDate date, UUID challengeId, String title, String category, Difficulty difficulty) {
}
