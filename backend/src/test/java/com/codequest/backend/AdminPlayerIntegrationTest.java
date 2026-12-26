package com.codequest.backend;

import java.util.UUID;

import com.codequest.backend.player.PlayerService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class AdminPlayerIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery";

	@Autowired
	MockMvc mvc;

	@Autowired
	PlayerService players;

	private static String unique() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}

	private String adminToken() throws Exception {
		String name = "adm_" + unique();
		players.ensureAdmin(name, name + "@example.com", PASSWORD);
		ResultActions res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"login":"%s","password":"%s"}""".formatted(name, PASSWORD))).andExpect(status().isOk());
		return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private String register(String name) throws Exception {
		ResultActions reg = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"username":"%s","email":"%s@example.com","password":"%s"}""".formatted(name, name, PASSWORD)))
				.andExpect(status().isCreated());
		return JsonPath.read(reg.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private ResultActions list(String token, String params) throws Exception {
		return mvc.perform(get("/api/admin/players" + params).header("Authorization", "Bearer " + token));
	}

	@Test
	void onlyAdminsMayListPlayers() throws Exception {
		mvc.perform(get("/api/admin/players")).andExpect(status().isUnauthorized());
		list(register("plr_" + unique()), "").andExpect(status().isForbidden());
	}

	@Test
	void listsPlayersWithTheirDetailsButNeverSecrets() throws Exception {
		String name = "find_" + unique();
		register(name);
		list(adminToken(), "?q=" + name)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].username").value(name))
				.andExpect(jsonPath("$.items[0].email").value(name + "@example.com"))
				.andExpect(jsonPath("$.items[0].role").value("PLAYER"))
				.andExpect(jsonPath("$.items[0].level").value(1))
				.andExpect(jsonPath("$.items[0].xp").value(0))
				.andExpect(jsonPath("$.items[0].played").value(0))
				.andExpect(content().string(not(containsString("password"))));
	}

	@Test
	void searchMatchesEmailCaseInsensitivelyAndTreatsWildcardsLiterally() throws Exception {
		String name = "mix_" + unique();
		register(name);
		String admin = adminToken();
		list(admin, "?q=" + name.toUpperCase()).andExpect(jsonPath("$.totalItems").value(1));
		list(admin, "?q=" + name + "@EXAMPLE").andExpect(jsonPath("$.totalItems").value(1));
		// A bare % or _ must not match everything.
		list(admin, "?q=%25").andExpect(jsonPath("$.totalItems").value(0));
		list(admin, "?q=_").andExpect(jsonPath("$.items", hasSize(org.hamcrest.Matchers.lessThanOrEqualTo(20))));
		list(admin, "?q=" + name + "%25").andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void pagesNewestFirstAndClampsTheSize() throws Exception {
		String tag = unique();
		for (int i = 0; i < 3; i++) {
			register("pg" + i + "_" + tag);
		}
		String admin = adminToken();
		list(admin, "?q=_" + tag + "&size=2&page=0")
				.andExpect(jsonPath("$.totalItems").value(3))
				.andExpect(jsonPath("$.items", hasSize(2)))
				.andExpect(jsonPath("$.items[0].username").value("pg2_" + tag));
		list(admin, "?q=_" + tag + "&size=2&page=1")
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].username").value("pg0_" + tag));
		list(admin, "?size=100000&page=-5")
				.andExpect(jsonPath("$.size").value(100))
				.andExpect(jsonPath("$.page").value(0));
	}
}
