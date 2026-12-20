package com.codequest.backend;

import java.util.UUID;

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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class AuthIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery";

	@Autowired
	MockMvc mvc;

	private static String unique() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
	}

	private ResultActions postJson(String path, String json) throws Exception {
		return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions register(String username, String email, String password) throws Exception {
		return postJson("/api/auth/register", """
				{"username":"%s","email":"%s","password":"%s"}""".formatted(username, email, password));
	}

	private ResultActions login(String login, String password) throws Exception {
		return postJson("/api/auth/login", """
				{"login":"%s","password":"%s"}""".formatted(login, password));
	}

	private static String field(ResultActions result, String path) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
	}

	@Test
	void registerReturnsTokensAndMeWorks() throws Exception {
		String name = "user_" + unique();
		ResultActions reg = register(name, name + "@example.com", PASSWORD)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tokenType").value("Bearer"));
		String access = field(reg, "$.accessToken");

		mvc.perform(get("/api/me").header("Authorization", "Bearer " + access))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(name))
				.andExpect(jsonPath("$.role").value("PLAYER"))
				.andExpect(jsonPath("$.xp").value(0))
				.andExpect(jsonPath("$.level").value(1))
				.andExpect(jsonPath("$.currentStreak").value(0))
				.andExpect(content().string(not(containsString("password"))));
	}

	@Test
	void duplicateUsernameIsRejectedCaseInsensitively() throws Exception {
		String name = "dup_" + unique();
		register(name, name + "@example.com", PASSWORD).andExpect(status().isCreated());
		register(name.toUpperCase(), "other_" + name + "@example.com", PASSWORD)
				.andExpect(status().isConflict());
	}

	@Test
	void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
		String name = "mail_" + unique();
		register(name, name + "@example.com", PASSWORD).andExpect(status().isCreated());
		register("x_" + unique(), (name + "@EXAMPLE.com"), PASSWORD).andExpect(status().isConflict());
	}

	@Test
	void invalidRegistrationIsRejected() throws Exception {
		register("ab", "a@example.com", PASSWORD).andExpect(status().isBadRequest());
		register("valid_" + unique(), "not-an-email", PASSWORD).andExpect(status().isBadRequest());
		register("valid_" + unique(), "v@example.com", "short").andExpect(status().isBadRequest());
		register("bad name!", "v@example.com", PASSWORD).andExpect(status().isBadRequest());
	}

	@Test
	void loginWorksWithUsernameAndEmail() throws Exception {
		String name = "login_" + unique();
		register(name, name + "@example.com", PASSWORD).andExpect(status().isCreated());

		login(name, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isNotEmpty());
		login(name + "@example.com", PASSWORD).andExpect(status().isOk());
	}

	@Test
	void wrongPasswordAndUnknownUserGetTheSameResponse() throws Exception {
		String name = "bad_" + unique();
		register(name, name + "@example.com", PASSWORD).andExpect(status().isCreated());

		String wrongPassword = login(name, "wrong-password-1").andExpect(status().isUnauthorized())
				.andReturn().getResponse().getContentAsString();
		String unknownUser = login("nobody_" + unique(), "wrong-password-1").andExpect(status().isUnauthorized())
				.andReturn().getResponse().getContentAsString();

		org.assertj.core.api.Assertions.assertThat(wrongPassword).isEqualTo(unknownUser);
	}

	@Test
	void meRequiresAValidToken() throws Exception {
		mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me").header("Authorization", "Bearer not.a.jwt")).andExpect(status().isUnauthorized());
	}

	@Test
	void refreshRotatesTokensAndOldOneIsRejected() throws Exception {
		String name = "ref_" + unique();
		ResultActions reg = register(name, name + "@example.com", PASSWORD);
		String first = field(reg, "$.refreshToken");

		ResultActions refreshed = postJson("/api/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(first)).andExpect(status().isOk());
		String second = field(refreshed, "$.refreshToken");

		postJson("/api/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(first)).andExpect(status().isUnauthorized());
		// Reusing the old token is treated as theft, so the newer token is revoked too.
		postJson("/api/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(second)).andExpect(status().isUnauthorized());
	}

	@Test
	void logoutRevokesTheRefreshToken() throws Exception {
		String name = "out_" + unique();
		String refresh = field(register(name, name + "@example.com", PASSWORD), "$.refreshToken");

		postJson("/api/auth/logout", """
				{"refreshToken":"%s"}""".formatted(refresh)).andExpect(status().isNoContent());
		postJson("/api/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(refresh)).andExpect(status().isUnauthorized());
		// Logging out twice, or with garbage, is harmless.
		postJson("/api/auth/logout", """
				{"refreshToken":"%s"}""".formatted(refresh)).andExpect(status().isNoContent());
	}

	@Test
	void unknownRefreshTokenIsRejected() throws Exception {
		postJson("/api/auth/refresh", """
				{"refreshToken":"does-not-exist"}""").andExpect(status().isUnauthorized());
	}
}
