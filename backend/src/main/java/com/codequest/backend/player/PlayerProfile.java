package com.codequest.backend.player;

import java.time.Instant;
import java.util.UUID;

/** Public view of a player; never exposes the password hash. */
public record PlayerProfile(
		UUID id,
		String username,
		String email,
		Role role,
		Instant createdAt,
		int xp,
		int level,
		int currentStreak) {
}
