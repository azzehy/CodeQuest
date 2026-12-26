package com.codequest.backend.player;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** What an admin sees about a registered player. Contains the e-mail address, so it is for admin endpoints only. */
public record PlayerAdminView(
		UUID id,
		String username,
		String email,
		Role role,
		Instant createdAt,
		int xp,
		int level,
		int currentStreak,
		int played,
		LocalDate lastPlayedOn) {
}
