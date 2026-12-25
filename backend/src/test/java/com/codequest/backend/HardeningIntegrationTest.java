package com.codequest.backend;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.codequest.backend.player.PlayerService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
		"app.rate-limit.enabled=true",
		"app.rate-limit.auth-per-minute=3",
		"app.rate-limit.play-per-minute=3",
		"app.rate-limit.trust-proxy-header=true",
		"app.cors.allowed-origins=http://localhost:4200",
		// Spring disables metrics export inside tests by default; this test checks the real endpoint.
		"management.defaults.metrics.export.enabled=true",
		"management.prometheus.metrics.export.enabled=true",
})
class HardeningIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery";
	private static final AtomicInteger IP = new AtomicInteger();

	@Autowired
	MockMvc mvc;
	@Autowired
	PlayerService players;

	private static String unique() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}

	/** Every call gets its own client address, so tests never throttle each other. */
	private static String freshIp() {
		return "10.1." + (IP.incrementAndGet() / 250) + "." + (IP.get() % 250);
	}

	private ResultActions login(String login, String password, String ip) throws Exception {
		return mvc.perform(post("/api/auth/login").header("X-Real-IP", ip).contentType(MediaType.APPLICATION_JSON)
				.content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(login, password)));
	}

	private String registerToken() throws Exception {
		String name = "plr_" + unique();
		ResultActions res = mvc.perform(post("/api/auth/register").header("X-Real-IP", freshIp())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"email\":\"%s@example.com\",\"password\":\"%s\"}"
						.formatted(name, name, PASSWORD)))
				.andExpect(status().isCreated());
		return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private String adminToken() throws Exception {
		String name = "adm_" + unique();
		players.ensureAdmin(name, name + "@example.com", PASSWORD);
		ResultActions res = login(name, PASSWORD, freshIp()).andExpect(status().isOk());
		return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private ResultActions as(MockHttpServletRequestBuilder request, String token) throws Exception {
		return mvc.perform(request.header("Authorization", "Bearer " + token));
	}

	// ---- rate limiting ----

	@Test
	void loginIsThrottledPerClientAddress() throws Exception {
		String ip = freshIp();
		for (int i = 0; i < 3; i++) {
			login("nobody_" + unique(), PASSWORD, ip).andExpect(status().isUnauthorized());
		}
		login("nobody_" + unique(), PASSWORD, ip).andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(header().string("Content-Type", "application/problem+json"))
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Try again in")));
		// Another client is unaffected.
		login("nobody_" + unique(), PASSWORD, freshIp()).andExpect(status().isUnauthorized());
	}

	@Test
	void registrationAndRefreshShareTheAuthLimit() throws Exception {
		String ip = freshIp();
		for (int i = 0; i < 3; i++) {
			mvc.perform(post("/api/auth/refresh").header("X-Real-IP", ip).contentType(MediaType.APPLICATION_JSON)
					.content("{\"refreshToken\":\"nope\"}")).andExpect(status().isUnauthorized());
		}
		mvc.perform(post("/api/auth/register").header("X-Real-IP", ip).contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"x\",\"email\":\"x\",\"password\":\"x\"}"))
				.andExpect(status().isTooManyRequests());
	}

	@Test
	void theLimitIsPerSocketAddressWhenTheProxyHeaderIsMissing() throws Exception {
		// MockMvc requests all come from 127.0.0.1: without X-Real-IP they share one bucket.
		int rejected = 0;
		for (int i = 0; i < 6; i++) {
			int code = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
					.content("{\"login\":\"u\",\"password\":\"p\"}")).andReturn().getResponse().getStatus();
			if (code == 429) {
				rejected++;
			}
		}
		assertThat(rejected).isGreaterThanOrEqualTo(3);
	}

	@Test
	void startAndAnswerAreThrottledPerPlayer() throws Exception {
		String a = registerToken();
		String b = registerToken();
		for (int i = 0; i < 3; i++) {
			as(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"1\"}"), a)
					.andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(429));
		}
		as(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"1\"}"), a)
				.andExpect(status().isTooManyRequests());
		as(post("/api/daily/start"), a).andExpect(status().isTooManyRequests());
		// A different player is not affected.
		as(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"1\"}"), b)
				.andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(429));
		// Reading is not throttled.
		for (int i = 0; i < 6; i++) {
			as(get("/api/me"), a).andExpect(status().isOk());
		}
	}

	// ---- headers, CORS, limits ----

	@Test
	void apiResponsesCarrySecurityHeaders() throws Exception {
		mvc.perform(get("/api/ping")).andExpect(status().isOk())
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
				.andExpect(header().exists("Permissions-Policy"))
				.andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
	}

	@Test
	void everyResponseGetsARequestIdAndBadClientIdsAreReplaced() throws Exception {
		mvc.perform(get("/api/ping").header("X-Request-Id", "abc12345-trace")).andExpect(header().string("X-Request-Id", "abc12345-trace"));
		String generated = mvc.perform(get("/api/ping").header("X-Request-Id", "bad id\nforged log line"))
				.andReturn().getResponse().getHeader("X-Request-Id");
		assertThat(generated).matches("^[0-9a-f-]{36}$");
	}

	@Test
	void onlyTheConfiguredOriginMayCallCrossOrigin() throws Exception {
		mvc.perform(options("/api/daily").header("Origin", "http://localhost:4200")
				.header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "authorization"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
		mvc.perform(options("/api/daily").header("Origin", "https://evil.example")
				.header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
		mvc.perform(get("/api/ping").header("Origin", "https://evil.example")).andExpect(status().isForbidden());
	}

	@Test
	void oversizedBodiesAreRejectedBeforeParsing() throws Exception {
		byte[] big = new byte[70_000];
		java.util.Arrays.fill(big, (byte) 'a');
		mvc.perform(post("/api/auth/login").header("X-Real-IP", freshIp()).contentType(MediaType.APPLICATION_JSON)
				.content(big)).andExpect(status().isPayloadTooLarge());
	}

	@Test
	void malformedInputGivesACleanErrorWithoutInternals() throws Exception {
		String body = mvc.perform(post("/api/auth/login").header("X-Real-IP", freshIp())
				.contentType(MediaType.APPLICATION_JSON).content("{not json")).andExpect(status().isBadRequest())
				.andReturn().getResponse().getContentAsString();
		assertThat(body).doesNotContain("Exception").doesNotContain("at com.").doesNotContain("org.springframework");
		mvc.perform(get("/api/admin/challenges/not-a-uuid").header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isBadRequest());
	}

	// ---- metrics ----

	@Test
	void metricsAreForAdminsOnlyAndCountBusinessEvents() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isOk());
		mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
		mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
		as(get("/actuator/prometheus"), registerToken()).andExpect(status().isForbidden());

		// Trigger one rejection so the counter exists.
		String ip = freshIp();
		for (int i = 0; i < 4; i++) {
			login("nobody_" + unique(), PASSWORD, ip);
		}
		String text = as(get("/actuator/prometheus"), adminToken()).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString();
		assertThat(text).contains("codequest_rate_limit_rejected_total{").contains("rule=\"auth\"");
		assertThat(text).contains("jvm_memory_used_bytes");
	}
}
