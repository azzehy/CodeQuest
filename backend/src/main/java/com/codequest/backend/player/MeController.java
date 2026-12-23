package com.codequest.backend.player;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

	private final PlayerService players;

	MeController(PlayerService players) {
		this.players = players;
	}

	@GetMapping("/api/me")
	PlayerProfile me(@AuthenticationPrincipal Jwt jwt) {
		return players.profile(UUID.fromString(jwt.getSubject()));
	}

	@GetMapping("/api/me/stats")
	PlayerStats stats(@AuthenticationPrincipal Jwt jwt) {
		return players.stats(UUID.fromString(jwt.getSubject()));
	}
}
