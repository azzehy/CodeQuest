package com.codequest.backend.admin;

import java.util.UUID;

import com.codequest.backend.challenge.ChallengeDetail;
import com.codequest.backend.challenge.ChallengeInput;
import com.codequest.backend.challenge.ChallengeService;
import com.codequest.backend.challenge.ChallengeStatus;
import com.codequest.backend.challenge.ChallengeSummary;
import com.codequest.backend.challenge.ChallengeType;
import com.codequest.backend.challenge.Difficulty;
import com.codequest.backend.challenge.PageResult;
import com.codequest.backend.challenge.ValidationResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Authoring and review workflow. Everything under /api/admin requires the ADMIN role. */
@RestController
@RequestMapping("/api/admin/challenges")
class AdminChallengeController {

	private final ChallengeService challenges;

	AdminChallengeController(ChallengeService challenges) {
		this.challenges = challenges;
	}

	record ChallengeRequest(
			@NotBlank @Size(max = 200) String title,
			@NotBlank @Size(min = 2, max = 40) String category,
			@NotNull Difficulty difficulty,
			@NotNull ChallengeType type,
			@NotNull JsonNode content) {

		ChallengeInput toInput() {
			return new ChallengeInput(title, category, difficulty, type, content);
		}
	}

	record CheckRequest(@NotNull String answer) {
	}

	@GetMapping
	PageResult<ChallengeSummary> list(
			@RequestParam(required = false) ChallengeStatus status,
			@RequestParam(required = false) ChallengeType type,
			@RequestParam(required = false) String category,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return challenges.list(status, type, category, page, size);
	}

	@GetMapping("/{id}")
	ChallengeDetail get(@PathVariable UUID id) {
		return challenges.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ChallengeDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChallengeRequest request) {
		return challenges.create(UUID.fromString(jwt.getSubject()), request.toInput());
	}

	@PutMapping("/{id}")
	ChallengeDetail update(@PathVariable UUID id, @Valid @RequestBody ChallengeRequest request) {
		return challenges.update(id, request.toInput());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable UUID id) {
		challenges.delete(id);
	}

	@PostMapping("/{id}/review")
	ChallengeDetail review(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return challenges.review(id, UUID.fromString(jwt.getSubject()));
	}

	@PostMapping("/{id}/send-back")
	ChallengeDetail sendBack(@PathVariable UUID id) {
		return challenges.sendBack(id);
	}

	@PostMapping("/{id}/publish")
	ChallengeDetail publish(@PathVariable UUID id) {
		return challenges.publish(id);
	}

	@PostMapping("/{id}/retire")
	ChallengeDetail retire(@PathVariable UUID id) {
		return challenges.retire(id);
	}

	/** Try an answer without recording anything; lets authors confirm the stored answer behaves as intended. */
	@PostMapping("/{id}/check")
	ValidationResult check(@PathVariable UUID id, @Valid @RequestBody CheckRequest request) {
		return challenges.check(id, request.answer());
	}
}
