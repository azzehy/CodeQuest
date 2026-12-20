package com.codequest.backend.player;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "player_progress")
public class PlayerProgress {

	@Id
	@Column(name = "player_id")
	private UUID playerId;

	@Column(nullable = false)
	private int xp;

	@Column(nullable = false)
	private int level;

	@Column(name = "current_streak", nullable = false)
	private int currentStreak;

	protected PlayerProgress() {
	}

	PlayerProgress(UUID playerId) {
		this.playerId = playerId;
		this.xp = 0;
		this.level = 1;
		this.currentStreak = 0;
	}

	public UUID getPlayerId() {
		return playerId;
	}

	public int getXp() {
		return xp;
	}

	public int getLevel() {
		return level;
	}

	public int getCurrentStreak() {
		return currentStreak;
	}
}
