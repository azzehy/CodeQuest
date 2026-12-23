package com.codequest.backend.player;

import java.time.LocalDate;
import java.util.UUID;

import com.codequest.backend.scoring.ScoringService;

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

	@Column(name = "longest_streak", nullable = false)
	private int longestStreak;

	@Column(name = "last_streak_date")
	private LocalDate lastStreakDate;

	@Column(name = "played_count", nullable = false)
	private int playedCount;

	@Column(name = "correct_count", nullable = false)
	private int correctCount;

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

	public int getLongestStreak() {
		return longestStreak;
	}

	public LocalDate getLastStreakDate() {
		return lastStreakDate;
	}

	public int getPlayedCount() {
		return playedCount;
	}

	public int getCorrectCount() {
		return correctCount;
	}

	/** Applies one finished attempt. Only the server's own scoring result ever reaches this. */
	void apply(AttemptResult attempt) {
		playedCount++;
		if (attempt.correct()) {
			correctCount++;
		}
		xp = (int) Math.min(Integer.MAX_VALUE, (long) xp + attempt.points());
		level = ScoringService.levelFor(xp);
		if (attempt.inTime()) {
			currentStreak = ScoringService.nextStreak(currentStreak, lastStreakDate, attempt.day());
			if (lastStreakDate == null || attempt.day().isAfter(lastStreakDate)) {
				lastStreakDate = attempt.day();
			}
			longestStreak = Math.max(longestStreak, currentStreak);
		}
	}
}
