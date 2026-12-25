package com.codequest.backend.leaderboard;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class LeaderboardController {

	private final LeaderboardService service;

	LeaderboardController(LeaderboardService service) {
		this.service = service;
	}

	@GetMapping("/api/leaderboard")
	LeaderboardPage leaderboard(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "daily") String scope,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + LeaderboardService.DEFAULT_PAGE_SIZE) int size) {
		return service.page(LeaderboardScope.parse(scope), page, size, UUID.fromString(jwt.getSubject()));
	}
}
