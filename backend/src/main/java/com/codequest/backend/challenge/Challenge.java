package com.codequest.backend.challenge;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "challenge")
class Challenge {

	@Id
	private UUID id;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private String category;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Difficulty difficulty;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ChallengeType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ChallengeStatus status;

	@Column(name = "author_id")
	private UUID authorId;

	@Column(name = "reviewer_id")
	private UUID reviewerId;

	/** Raw JSON text of the type-specific content. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private String content;

	@Column(name = "seed_key")
	private String seedKey;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	protected Challenge() {
	}

	Challenge(UUID authorId, String title, String category, Difficulty difficulty, ChallengeType type,
			String content) {
		this.id = UUID.randomUUID();
		this.authorId = authorId;
		this.title = title;
		this.category = category;
		this.difficulty = difficulty;
		this.type = type;
		this.content = content;
		this.status = ChallengeStatus.DRAFT;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	/** Creates an already-published seed challenge with no human author. */
	static Challenge seed(String seedKey, String title, String category, Difficulty difficulty,
			ChallengeType type, String content) {
		Challenge c = new Challenge(null, title, category, difficulty, type, content);
		c.seedKey = seedKey;
		c.status = ChallengeStatus.PUBLISHED;
		c.publishedAt = c.createdAt;
		return c;
	}

	/** Edits are only allowed before publication; editing a reviewed challenge sends it back to DRAFT. */
	void edit(String title, String category, Difficulty difficulty, ChallengeType type, String content) {
		this.title = title;
		this.category = category;
		this.difficulty = difficulty;
		this.type = type;
		this.content = content;
		this.status = ChallengeStatus.DRAFT;
		this.reviewerId = null;
		touch();
	}

	void markReviewed(UUID reviewer) {
		this.status = ChallengeStatus.REVIEWED;
		this.reviewerId = reviewer;
		touch();
	}

	void sendBackToDraft() {
		this.status = ChallengeStatus.DRAFT;
		this.reviewerId = null;
		touch();
	}

	void publish() {
		this.status = ChallengeStatus.PUBLISHED;
		this.publishedAt = Instant.now();
		touch();
	}

	void retire() {
		this.status = ChallengeStatus.RETIRED;
		touch();
	}

	private void touch() {
		this.updatedAt = Instant.now();
	}

	UUID getId() {
		return id;
	}

	String getTitle() {
		return title;
	}

	String getCategory() {
		return category;
	}

	Difficulty getDifficulty() {
		return difficulty;
	}

	ChallengeType getType() {
		return type;
	}

	ChallengeStatus getStatus() {
		return status;
	}

	UUID getAuthorId() {
		return authorId;
	}

	UUID getReviewerId() {
		return reviewerId;
	}

	String getContent() {
		return content;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

	Instant getUpdatedAt() {
		return updatedAt;
	}

	Instant getPublishedAt() {
		return publishedAt;
	}
}
