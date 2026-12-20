package com.codequest.backend.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "refresh_token")
class RefreshToken {

	@Id
	private UUID id;

	@Column(name = "player_id", nullable = false)
	private UUID playerId;

	@Column(name = "token_hash", nullable = false, unique = true)
	private String tokenHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(nullable = false)
	private boolean revoked;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected RefreshToken() {
	}

	RefreshToken(UUID playerId, String tokenHash, Instant expiresAt) {
		this.id = UUID.randomUUID();
		this.playerId = playerId;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
		this.revoked = false;
		this.createdAt = Instant.now();
	}

	UUID getPlayerId() {
		return playerId;
	}

	boolean isRevoked() {
		return revoked;
	}

	boolean isExpired(Instant now) {
		return !expiresAt.isAfter(now);
	}

	void revoke() {
		this.revoked = true;
	}
}
