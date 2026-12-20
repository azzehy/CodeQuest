package com.codequest.backend.auth;

import com.codequest.backend.player.PlayerProfile;
import com.codequest.backend.player.PlayerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

	private final PlayerService players;
	private final TokenService tokens;

	AuthController(PlayerService players, TokenService tokens) {
		this.players = players;
		this.tokens = tokens;
	}

	record RegisterRequest(
			@NotBlank @Size(min = 3, max = 30)
			@Pattern(regexp = "^[A-Za-z0-9_]+$", message = "may only contain letters, digits and underscores")
			String username,
			@NotBlank @Email @Size(max = 254) String email,
			// BCrypt only uses the first 72 bytes, so longer passwords are rejected rather than truncated.
			@NotBlank @Size(min = 8, max = 72) String password) {
	}

	record LoginRequest(@NotBlank String login, @NotBlank String password) {
	}

	record RefreshRequest(@NotBlank String refreshToken) {
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	AuthResponse register(@Valid @RequestBody RegisterRequest request) {
		PlayerProfile player = players.register(request.username(), request.email(), request.password());
		return tokens.issue(player);
	}

	@PostMapping("/login")
	AuthResponse login(@Valid @RequestBody LoginRequest request) {
		PlayerProfile player = players.authenticate(request.login(), request.password())
				.orElseThrow(InvalidCredentialsException::new);
		return tokens.issue(player);
	}

	@PostMapping("/refresh")
	AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
		PlayerProfile player = players.profile(tokens.consume(request.refreshToken()));
		return tokens.issue(player);
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(@Valid @RequestBody RefreshRequest request) {
		tokens.revoke(request.refreshToken());
	}
}
