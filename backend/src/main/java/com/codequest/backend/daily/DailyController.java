package com.codequest.backend.daily;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/daily")
class DailyController {

	private final DailyService daily;

	DailyController(DailyService daily) {
		this.daily = daily;
	}

	record AnswerRequest(@NotNull @Size(max = 2000) String answer) {
	}

	private static UUID playerId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping
	DailyView today(@AuthenticationPrincipal Jwt jwt) {
		return daily.today(playerId(jwt));
	}

	@PostMapping("/start")
	DailyView start(@AuthenticationPrincipal Jwt jwt) {
		return daily.start(playerId(jwt));
	}

	@PostMapping("/answer")
	DailyView answer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AnswerRequest request) {
		return daily.answer(playerId(jwt), request.answer());
	}
}
