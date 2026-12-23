package com.codequest.backend.challenge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Public API of the challenge module: authoring, review workflow and answer checking. */
@Service
public class ChallengeService {

	private final ChallengeRepository challenges;
	private final ChallengeValidators validators;
	private final JsonMapper mapper;
	private final boolean allowSelfReview;

	ChallengeService(ChallengeRepository challenges, ChallengeValidators validators, JsonMapper mapper,
			@Value("${app.challenge.allow-self-review:false}") boolean allowSelfReview) {
		this.challenges = challenges;
		this.validators = validators;
		this.mapper = mapper;
		this.allowSelfReview = allowSelfReview;
	}

	@Transactional
	public ChallengeDetail create(UUID authorId, ChallengeInput input) {
		validators.get(input.type()).checkContent(input.content());
		Challenge challenge = new Challenge(authorId, input.title().strip(), normalizeCategory(input.category()),
				input.difficulty(), input.type(), mapper.writeValueAsString(input.content()));
		return toDetail(challenges.save(challenge));
	}

	@Transactional
	public ChallengeDetail update(UUID id, ChallengeInput input) {
		Challenge challenge = load(id);
		if (challenge.getStatus() == ChallengeStatus.PUBLISHED || challenge.getStatus() == ChallengeStatus.RETIRED) {
			throw new ChallengeStateException("Published or retired challenges cannot be edited; create a new one");
		}
		validators.get(input.type()).checkContent(input.content());
		challenge.edit(input.title().strip(), normalizeCategory(input.category()), input.difficulty(), input.type(),
				mapper.writeValueAsString(input.content()));
		return toDetail(challenge);
	}

	@Transactional(readOnly = true)
	public ChallengeDetail get(UUID id) {
		return toDetail(load(id));
	}

	@Transactional(readOnly = true)
	public PageResult<ChallengeSummary> list(ChallengeStatus status, ChallengeType type, String category, int page,
			int size) {
		Specification<Challenge> spec = (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (type != null) {
				predicates.add(cb.equal(root.get("type"), type));
			}
			if (category != null && !category.isBlank()) {
				predicates.add(cb.equal(root.get("category"), normalizeCategory(category)));
			}
			return cb.and(predicates.toArray(new Predicate[0]));
		};
		int safeSize = Math.min(Math.max(size, 1), 100);
		Page<Challenge> result = challenges.findAll(spec,
				PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "updatedAt")));
		return new PageResult<>(result.getContent().stream().map(ChallengeService::toSummary).toList(),
				result.getNumber(), result.getSize(), result.getTotalElements());
	}

	/** DRAFT -> REVIEWED. The reviewer must not be the author unless self-review is explicitly allowed. */
	@Transactional
	public ChallengeDetail review(UUID id, UUID reviewerId) {
		Challenge challenge = load(id);
		requireStatus(challenge, ChallengeStatus.DRAFT, "review");
		if (!allowSelfReview && reviewerId.equals(challenge.getAuthorId())) {
			throw new SelfReviewException();
		}
		validators.get(challenge.getType()).checkContent(readContent(challenge));
		challenge.markReviewed(reviewerId);
		return toDetail(challenge);
	}

	/** REVIEWED -> DRAFT, e.g. when the reviewer finds a problem. */
	@Transactional
	public ChallengeDetail sendBack(UUID id) {
		Challenge challenge = load(id);
		requireStatus(challenge, ChallengeStatus.REVIEWED, "send back");
		challenge.sendBackToDraft();
		return toDetail(challenge);
	}

	/** REVIEWED -> PUBLISHED. */
	@Transactional
	public ChallengeDetail publish(UUID id) {
		Challenge challenge = load(id);
		requireStatus(challenge, ChallengeStatus.REVIEWED, "publish");
		challenge.publish();
		return toDetail(challenge);
	}

	/** PUBLISHED -> RETIRED. */
	@Transactional
	public ChallengeDetail retire(UUID id) {
		Challenge challenge = load(id);
		requireStatus(challenge, ChallengeStatus.PUBLISHED, "retire");
		challenge.retire();
		return toDetail(challenge);
	}

	/** Only drafts can be deleted; anything that was reviewed or published is kept for the record. */
	@Transactional
	public void delete(UUID id) {
		Challenge challenge = load(id);
		requireStatus(challenge, ChallengeStatus.DRAFT, "delete");
		challenges.delete(challenge);
	}

	/** Lets an author try an answer against a challenge in any status, without recording anything. */
	@Transactional(readOnly = true)
	public ValidationResult check(UUID id, String answer) {
		Challenge challenge = load(id);
		return validators.get(challenge.getType()).validate(readContent(challenge), answer);
	}

	/** Ids of every currently published challenge, for the daily event picker. */
	@Transactional(readOnly = true)
	public List<UUID> publishedIds() {
		return challenges.findIdsByStatus(ChallengeStatus.PUBLISHED);
	}

	@Transactional(readOnly = true)
	public ChallengeSummary summary(UUID id) {
		return toSummary(load(id));
	}

	/**
	 * What a player may see before answering. Retired challenges stay viewable so a player who already
	 * started one is not cut off when an admin retires it mid-day; drafts and reviewed ones never are.
	 */
	@Transactional(readOnly = true)
	public PlayerChallenge playerChallenge(UUID id) {
		Challenge challenge = load(id);
		if (challenge.getStatus() != ChallengeStatus.PUBLISHED && challenge.getStatus() != ChallengeStatus.RETIRED) {
			throw new ChallengeNotFoundException();
		}
		JsonNode view = validators.get(challenge.getType()).publicView(readContent(challenge));
		return new PlayerChallenge(challenge.getId(), challenge.getTitle(), challenge.getCategory(),
				challenge.getDifficulty(), challenge.getType(), view);
	}

	private Challenge load(UUID id) {
		return challenges.findById(id).orElseThrow(ChallengeNotFoundException::new);
	}

	private static void requireStatus(Challenge challenge, ChallengeStatus required, String action) {
		if (challenge.getStatus() != required) {
			throw new ChallengeStateException(
					"Cannot " + action + " a challenge that is " + challenge.getStatus() + " (must be " + required + ")");
		}
	}

	private static String normalizeCategory(String category) {
		return category.strip().toLowerCase(Locale.ROOT);
	}

	private JsonNode readContent(Challenge challenge) {
		return mapper.readTree(challenge.getContent());
	}

	private static ChallengeSummary toSummary(Challenge c) {
		return new ChallengeSummary(c.getId(), c.getTitle(), c.getCategory(), c.getDifficulty(), c.getType(),
				c.getStatus(), c.getAuthorId(), c.getCreatedAt(), c.getUpdatedAt());
	}

	private ChallengeDetail toDetail(Challenge c) {
		return new ChallengeDetail(c.getId(), c.getTitle(), c.getCategory(), c.getDifficulty(), c.getType(),
				c.getStatus(), c.getAuthorId(), c.getReviewerId(), readContent(c), c.getCreatedAt(), c.getUpdatedAt(),
				c.getPublishedAt());
	}
}
