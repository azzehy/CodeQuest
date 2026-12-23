package com.codequest.backend.admin;

import com.codequest.backend.player.PlayerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first admin from the environment (ADMIN_USERNAME, ADMIN_EMAIL, ADMIN_PASSWORD) so
 * there is a way to author content. Does nothing unless all three are set.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
	private static final int MIN_PASSWORD_LENGTH = 12;

	private final PlayerService players;
	private final String username;
	private final String email;
	private final String password;

	AdminBootstrap(PlayerService players,
			@Value("${app.admin.username:}") String username,
			@Value("${app.admin.email:}") String email,
			@Value("${app.admin.password:}") String password) {
		this.players = players;
		this.username = username;
		this.email = email;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (username.isBlank() || email.isBlank() || password.isBlank()) {
			return;
		}
		if (password.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalStateException(
					"ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
		}
		players.ensureAdmin(username, email, password);
		log.info("Admin account '{}' is ready", username);
	}
}
