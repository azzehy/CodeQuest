package com.codequest.backend.player;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API of the player module. */
@Service
public class PlayerService {

	private final PlayerRepository players;
	private final PlayerProgressRepository progress;
	private final PasswordEncoder passwordEncoder;

	PlayerService(PlayerRepository players, PlayerProgressRepository progress, PasswordEncoder passwordEncoder) {
		this.players = players;
		this.progress = progress;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public PlayerProfile register(String username, String email, String rawPassword) {
		String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
		String trimmedUsername = username.trim();

		if (players.existsByUsernameIgnoreCase(trimmedUsername)) {
			throw new PlayerConflictException("Username is already taken");
		}
		if (players.existsByEmailIgnoreCase(normalizedEmail)) {
			throw new PlayerConflictException("Email is already registered");
		}

		try {
			Player player = players.saveAndFlush(
					new Player(trimmedUsername, normalizedEmail, passwordEncoder.encode(rawPassword)));
			PlayerProgress created = progress.save(new PlayerProgress(player.getId()));
			return toProfile(player, created);
		}
		catch (DataIntegrityViolationException ex) {
			// Lost a race against a concurrent registration; the unique indexes are the source of truth.
			throw new PlayerConflictException("Username or email is already registered");
		}
	}

	/**
	 * Makes sure an admin account exists (used for first-run setup). An existing player with the same
	 * username is promoted; its password is left unchanged.
	 */
	@Transactional
	public void ensureAdmin(String username, String email, String rawPassword) {
		Optional<Player> existing = players.findByUsernameIgnoreCase(username.trim());
		if (existing.isPresent()) {
			existing.get().promoteToAdmin();
			return;
		}
		PlayerProfile created = register(username, email, rawPassword);
		players.findById(created.id()).orElseThrow().promoteToAdmin();
	}

	/**
	 * Checks credentials. Returns empty for an unknown login or a wrong password so callers
	 * cannot tell the two apart. A dummy hash comparison keeps timing similar in both cases.
	 */
	@Transactional(readOnly = true)
	public Optional<PlayerProfile> authenticate(String login, String rawPassword) {
		String trimmed = login.trim();
		Optional<Player> found = trimmed.contains("@")
				? players.findByEmailIgnoreCase(trimmed)
				: players.findByUsernameIgnoreCase(trimmed);

		if (found.isEmpty()) {
			passwordEncoder.matches(rawPassword, DummyHash.VALUE);
			return Optional.empty();
		}
		Player player = found.get();
		if (!passwordEncoder.matches(rawPassword, player.getPasswordHash())) {
			return Optional.empty();
		}
		return Optional.of(profile(player.getId()));
	}

	@Transactional(readOnly = true)
	public PlayerProfile profile(UUID playerId) {
		Player player = players.findById(playerId)
				.orElseThrow(() -> new PlayerNotFoundException("Player not found"));
		PlayerProgress playerProgress = progress.findById(playerId)
				.orElseThrow(() -> new PlayerNotFoundException("Player progress not found"));
		return toProfile(player, playerProgress);
	}

	private static PlayerProfile toProfile(Player p, PlayerProgress pr) {
		return new PlayerProfile(p.getId(), p.getUsername(), p.getEmail(), p.getRole(), p.getCreatedAt(),
				pr.getXp(), pr.getLevel(), pr.getCurrentStreak());
	}

	/** A valid BCrypt hash of a throwaway string, used to equalise timing for unknown logins. */
	private static final class DummyHash {
		static final String VALUE = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
				.encode("codequest-dummy-password");
	}
}
