package com.codequest.backend.admin;

import com.codequest.backend.player.PlayerDirectory;
import com.codequest.backend.player.PlayerPage;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only list of registered players. Protected by the /api/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/admin/players")
class AdminPlayerController {

	private final PlayerDirectory directory;

	AdminPlayerController(PlayerDirectory directory) {
		this.directory = directory;
	}

	@GetMapping
	PlayerPage list(
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return directory.search(q, page, size);
	}
}
