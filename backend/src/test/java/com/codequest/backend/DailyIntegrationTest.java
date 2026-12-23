package com.codequest.backend;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import com.codequest.backend.challenge.ChallengeDetail;
import com.codequest.backend.challenge.ChallengeInput;
import com.codequest.backend.challenge.ChallengeService;
import com.codequest.backend.challenge.ChallengeType;
import com.codequest.backend.challenge.Difficulty;
import com.codequest.backend.daily.DailyService;
import com.codequest.backend.player.PlayerService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfig.class, DailyIntegrationTest.ClockConfig.class })
class DailyIntegrationTest {

	@TestConfiguration(proxyBeanMethods = false)
	static class ClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock();
		}
	}

	private static final String PASSWORD = "correct-horse-battery";
	private static final AtomicInteger DAY = new AtomicInteger();
	private static final String MC = """
			{"question":"Pick b","options":["a","b","c"],"correctIndex":1,"explanation":"Because b."}""";

	@Autowired
	MockMvc mvc;
	@Autowired
	MutableClock clock;
	@Autowired
	PlayerService players;
	@Autowired
	ChallengeService challenges;
	@Autowired
	DailyService daily;
	@Autowired
	JsonMapper mapper;

	private static String unique() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}

	// ---- fixtures ----

	private UUID admin() {
		String name = "adm_" + unique();
		players.ensureAdmin(name, name + "@example.com", PASSWORD);
		return players.authenticate(name, PASSWORD).orElseThrow().id();
	}

	private UUID publishedChallenge(Difficulty difficulty) {
		ChallengeDetail c = challenges.create(admin(), new ChallengeInput("Daily " + unique(), "daily-test",
				difficulty, ChallengeType.MULTIPLE_CHOICE, mapper.readTree(MC)));
		challenges.review(c.id(), admin());
		challenges.publish(c.id());
		return c.id();
	}

	/** Schedules the challenge for a brand-new day and moves the clock to noon of that day. */
	private LocalDate dayWith(UUID challengeId) {
		LocalDate day = LocalDate.of(2200, 1, 1).plusDays(DAY.incrementAndGet());
		clock.set(day.minusDays(1).atTime(12, 0).toInstant(java.time.ZoneOffset.UTC));
		daily.schedule(day, challengeId);
		clock.set(day.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC));
		return day;
	}

	private String token(boolean admin) throws Exception {
		String name = (admin ? "adm_" : "plr_") + unique();
		if (admin) {
			players.ensureAdmin(name, name + "@example.com", PASSWORD);
			ResultActions res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
					.content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(name, PASSWORD)))
					.andExpect(status().isOk());
			return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
		}
		ResultActions res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"email\":\"%s@example.com\",\"password\":\"%s\"}"
						.formatted(name, name, PASSWORD)))
				.andExpect(status().isCreated());
		return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private ResultActions call(MockHttpServletRequestBuilder request, String token) throws Exception {
		return mvc.perform(request.header("Authorization", "Bearer " + token));
	}

	private ResultActions answer(String token, String answer) throws Exception {
		return call(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON)
				.content("{\"answer\":\"%s\"}".formatted(answer)), token);
	}

	private String body(ResultActions r) throws Exception {
		return r.andReturn().getResponse().getContentAsString();
	}

	// ---- tests ----

	@Test
	void requiresAuthentication() throws Exception {
		mvc.perform(get("/api/daily")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/daily/start")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"1\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void beforeStartingOnlyMetadataIsRevealed() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		ResultActions r = call(get("/api/daily"), t).andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("NOT_STARTED"))
				.andExpect(jsonPath("$.category").value("daily-test"))
				.andExpect(jsonPath("$.difficulty").value("EASY"))
				.andExpect(jsonPath("$.timeLimitSeconds").value(90))
				.andExpect(jsonPath("$.challenge").doesNotExist())
				.andExpect(jsonPath("$.title").doesNotExist())
				.andExpect(jsonPath("$.result").doesNotExist());
		assertThat(body(r)).doesNotContain("Pick b").doesNotContain("Because b");
	}

	@Test
	void startingRevealsTheQuestionButNeverTheAnswer() throws Exception {
		dayWith(publishedChallenge(Difficulty.MEDIUM));
		String t = token(false);
		ResultActions r = call(post("/api/daily/start"), t).andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.secondsRemaining").value(120))
				.andExpect(jsonPath("$.challenge.question").value("Pick b"))
				.andExpect(jsonPath("$.challenge.options.length()").value(3));
		assertThat(body(r)).doesNotContain("correctIndex").doesNotContain("explanation").doesNotContain("Because b");
		// A later read must not leak it either.
		assertThat(body(call(get("/api/daily"), t))).doesNotContain("correctIndex").doesNotContain("Because b");
	}

	@Test
	void startingAgainNeverResetsTheTimer() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t).andExpect(jsonPath("$.secondsRemaining").value(90));
		clock.advance(Duration.ofSeconds(30));
		call(post("/api/daily/start"), t).andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.secondsRemaining").value(60));
	}

	@Test
	void correctAnswerCompletesTheAttemptAndSecondAttemptsAreRejected() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t).andExpect(status().isOk());

		answer(t, "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("COMPLETED"))
				.andExpect(jsonPath("$.result.correct").value(true))
				.andExpect(jsonPath("$.result.timedOut").value(false))
				.andExpect(jsonPath("$.result.correctAnswer").value("1"))
				.andExpect(jsonPath("$.result.explanation").value("Because b."));

		answer(t, "0").andExpect(status().isConflict());
		answer(t, "1").andExpect(status().isConflict());
		call(get("/api/daily"), t).andExpect(jsonPath("$.state").value("COMPLETED"))
				.andExpect(jsonPath("$.result.correct").value(true));
		// Starting again must not reopen a finished attempt.
		call(post("/api/daily/start"), t).andExpect(jsonPath("$.state").value("COMPLETED"));
		answer(t, "1").andExpect(status().isConflict());
	}

	@Test
	void wrongAnswerIsRecordedAsWrong() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t);
		answer(t, "2").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.correct").value(false))
				.andExpect(jsonPath("$.result.submittedAnswer").value("2"))
				.andExpect(jsonPath("$.result.correctAnswer").value("1"));
	}

	@Test
	void answeringBeforeStartingIsRejected() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		answer(token(false), "1").andExpect(status().isConflict());
	}

	@Test
	void anAnswerWithinTheGraceAllowanceStillCounts() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t);
		clock.advance(Duration.ofSeconds(91));
		answer(t, "1").andExpect(jsonPath("$.result.timedOut").value(false))
				.andExpect(jsonPath("$.result.correct").value(true));
	}

	@Test
	void aLateAnswerIsATimeoutEvenIfItIsRight() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t);
		clock.advance(Duration.ofSeconds(93));
		answer(t, "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("COMPLETED"))
				.andExpect(jsonPath("$.result.timedOut").value(true))
				.andExpect(jsonPath("$.result.correct").value(false))
				.andExpect(jsonPath("$.result.submittedAnswer").doesNotExist());
		answer(t, "1").andExpect(status().isConflict());
	}

	@Test
	void anExpiredAttemptWithoutAnswerIsFinalisedOnRead() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t);
		clock.advance(Duration.ofMinutes(10));
		call(get("/api/daily"), t).andExpect(jsonPath("$.state").value("COMPLETED"))
				.andExpect(jsonPath("$.result.timedOut").value(true))
				.andExpect(jsonPath("$.result.correct").value(false));
		answer(t, "1").andExpect(status().isConflict());
	}

	@Test
	void playersDoNotAffectEachOther() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String a = token(false);
		String b = token(false);
		call(post("/api/daily/start"), a);
		answer(a, "1").andExpect(status().isOk());
		call(get("/api/daily"), b).andExpect(jsonPath("$.state").value("NOT_STARTED"));
		call(post("/api/daily/start"), b).andExpect(jsonPath("$.state").value("IN_PROGRESS"));
		answer(b, "0").andExpect(jsonPath("$.result.correct").value(false));
	}

	@Test
	void simultaneousSubmissionsRecordExactlyOneAnswer() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		call(post("/api/daily/start"), t);

		ExecutorService pool = Executors.newFixedThreadPool(8);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				results.add(pool.submit(() -> answer(t, "1").andReturn().getResponse().getStatus()));
			}
			int ok = 0;
			int conflict = 0;
			for (Future<Integer> f : results) {
				int status = f.get();
				if (status == 200) {
					ok++;
				}
				else if (status == 409) {
					conflict++;
				}
			}
			assertThat(ok).isEqualTo(1);
			assertThat(conflict).isEqualTo(7);
		}
		finally {
			pool.shutdownNow();
		}
	}

	@Test
	void simultaneousStartsCreateOneSession() throws Exception {
		dayWith(publishedChallenge(Difficulty.EASY));
		String t = token(false);
		ExecutorService pool = Executors.newFixedThreadPool(6);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 6; i++) {
				results.add(pool.submit(() -> call(post("/api/daily/start"), t).andReturn().getResponse().getStatus()));
			}
			for (Future<Integer> f : results) {
				assertThat(f.get()).isEqualTo(200);
			}
		}
		finally {
			pool.shutdownNow();
		}
		call(get("/api/daily"), t).andExpect(jsonPath("$.state").value("IN_PROGRESS"));
	}

	@Test
	void aDayWithoutAScheduledChallengeGetsOneAutomaticallyAndEveryoneSharesIt() throws Exception {
		publishedChallenge(Difficulty.EASY);
		LocalDate day = LocalDate.of(2200, 1, 1).plusDays(DAY.incrementAndGet());
		clock.set(day.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC));

		String a = token(false);
		String b = token(false);
		String titleA = JsonPath.read(body(call(post("/api/daily/start"), a)), "$.title");
		String titleB = JsonPath.read(body(call(post("/api/daily/start"), b)), "$.title");
		assertThat(titleA).isEqualTo(titleB);
	}

	@Test
	void challengesAlreadyStartedSurviveBeingRetired() throws Exception {
		UUID id = publishedChallenge(Difficulty.EASY);
		dayWith(id);
		String started = token(false);
		call(post("/api/daily/start"), started).andExpect(status().isOk());

		challenges.retire(id);

		call(get("/api/daily"), started).andExpect(jsonPath("$.state").value("IN_PROGRESS"));
		answer(started, "1").andExpect(status().isOk()).andExpect(jsonPath("$.result.correct").value(true));
		// Nobody new can begin a retired challenge.
		call(post("/api/daily/start"), token(false)).andExpect(status().isServiceUnavailable());
	}

	@Test
	void adminsCanScheduleOnlyPublishedChallengesOnFutureDays() throws Exception {
		UUID published = publishedChallenge(Difficulty.EASY);
		ChallengeDetail draft = challenges.create(admin(), new ChallengeInput("Draft " + unique(), "daily-test",
				Difficulty.EASY, ChallengeType.MULTIPLE_CHOICE, mapper.readTree(MC)));
		LocalDate today = LocalDate.of(2200, 1, 1).plusDays(DAY.incrementAndGet());
		clock.set(today.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC));
		String adminToken = token(true);
		String tomorrow = today.plusDays(1).toString();

		call(post("/api/admin/daily").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"%s\",\"challengeId\":\"%s\"}".formatted(tomorrow, published)), token(false))
				.andExpect(status().isForbidden());
		call(post("/api/admin/daily").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"%s\",\"challengeId\":\"%s\"}".formatted(today, published)), adminToken)
				.andExpect(status().isConflict());
		call(post("/api/admin/daily").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"%s\",\"challengeId\":\"%s\"}".formatted(today.minusDays(1), published)),
				adminToken).andExpect(status().isConflict());
		call(post("/api/admin/daily").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"%s\",\"challengeId\":\"%s\"}".formatted(tomorrow, draft.id())), adminToken)
				.andExpect(status().isConflict());

		call(post("/api/admin/daily").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"%s\",\"challengeId\":\"%s\"}".formatted(tomorrow, published)), adminToken)
				.andExpect(status().isOk()).andExpect(jsonPath("$.challengeId").value(published.toString()));

		// Rescheduling a future day replaces the earlier choice.
		UUID other = publishedChallenge(Difficulty.HARD);
		call(post("/api/admin/daily").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"%s\",\"challengeId\":\"%s\"}".formatted(tomorrow, other)), adminToken)
				.andExpect(status().isOk()).andExpect(jsonPath("$.difficulty").value("HARD"));
		call(get("/api/admin/daily").param("from", tomorrow).param("to", tomorrow), adminToken)
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].challengeId").value(other.toString()));
	}

	@Test
	void theStartOfEachDayBringsAFreshChallenge() throws Exception {
		UUID first = publishedChallenge(Difficulty.EASY);
		LocalDate day = dayWith(first);
		String t = token(false);
		call(post("/api/daily/start"), t);
		answer(t, "1").andExpect(status().isOk());

		UUID second = publishedChallenge(Difficulty.EASY);
		clock.set(day.plusDays(1).minusDays(1).atTime(12, 0).toInstant(java.time.ZoneOffset.UTC));
		daily.schedule(day.plusDays(1), second);
		clock.set(Instant.parse(day.plusDays(1) + "T00:00:01Z"));

		call(get("/api/daily"), t).andExpect(jsonPath("$.state").value("NOT_STARTED"))
				.andExpect(jsonPath("$.date").value(day.plusDays(1).toString()));
	}
}
