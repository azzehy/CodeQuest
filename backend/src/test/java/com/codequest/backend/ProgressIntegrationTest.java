package com.codequest.backend;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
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

/** Points, XP, level and streak, end to end through the HTTP API with a movable clock. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfig.class, ProgressIntegrationTest.ClockConfig.class })
class ProgressIntegrationTest {

	@TestConfiguration(proxyBeanMethods = false)
	static class ClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock();
		}
	}

	private static final String PASSWORD = "correct-horse-battery";
	private static final AtomicInteger BLOCK = new AtomicInteger();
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

	private UUID newAdmin() {
		String name = "adm_" + unique();
		players.ensureAdmin(name, name + "@example.com", PASSWORD);
		return players.authenticate(name, PASSWORD).orElseThrow().id();
	}

	/** A run of unused days: scheduled in advance, played one at a time by moving the clock. */
	private LocalDate[] days(Difficulty difficulty, int count) {
		UUID admin = newAdmin();
		UUID reviewer = newAdmin();
		LocalDate start = LocalDate.of(2300, 1, 1).plusDays(BLOCK.incrementAndGet() * 20L);
		clock.set(start.minusDays(1).atTime(12, 0).toInstant(ZoneOffset.UTC));
		LocalDate[] result = new LocalDate[count];
		for (int i = 0; i < count; i++) {
			ChallengeDetail c = challenges.create(admin, new ChallengeInput("Score " + unique(), "scoring-test",
					difficulty, ChallengeType.MULTIPLE_CHOICE, mapper.readTree(MC)));
			challenges.review(c.id(), reviewer);
			challenges.publish(c.id());
			result[i] = start.plusDays(i);
			daily.schedule(result[i], c.id());
		}
		return result;
	}

	private void goTo(LocalDate day) {
		clock.set(day.atTime(12, 0).toInstant(ZoneOffset.UTC));
	}

	private String register() throws Exception {
		String name = "plr_" + unique();
		ResultActions res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"email\":\"%s@example.com\",\"password\":\"%s\"}"
						.formatted(name, name, PASSWORD)))
				.andExpect(status().isCreated());
		return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private ResultActions call(MockHttpServletRequestBuilder request, String token) throws Exception {
		return mvc.perform(request.header("Authorization", "Bearer " + token));
	}

	private void start(String token) throws Exception {
		call(post("/api/daily/start"), token).andExpect(status().isOk());
	}

	private ResultActions answer(String token, String body) throws Exception {
		return call(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON).content(body), token);
	}

	private ResultActions answerIndex(String token, int index) throws Exception {
		return answer(token, "{\"answer\":\"%d\"}".formatted(index));
	}

	private ResultActions stats(String token) throws Exception {
		return call(get("/api/me/stats"), token).andExpect(status().isOk());
	}

	@Test
	void statsRequireAuthentication() throws Exception {
		mvc.perform(get("/api/me/stats")).andExpect(status().isUnauthorized());
	}

	@Test
	void aNewPlayerStartsAtZero() throws Exception {
		stats(register()).andExpect(jsonPath("$.xp").value(0)).andExpect(jsonPath("$.level").value(1))
				.andExpect(jsonPath("$.xpIntoLevel").value(0)).andExpect(jsonPath("$.xpForNextLevel").value(100))
				.andExpect(jsonPath("$.currentStreak").value(0)).andExpect(jsonPath("$.longestStreak").value(0))
				.andExpect(jsonPath("$.played").value(0)).andExpect(jsonPath("$.correct").value(0));
	}

	@Test
	void aFastCorrectAnswerEarnsBasePlusSpeedBonus() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		answerIndex(t, 1).andExpect(status().isOk()).andExpect(jsonPath("$.result.points").value(150));
		stats(t).andExpect(jsonPath("$.xp").value(150)).andExpect(jsonPath("$.level").value(2))
				.andExpect(jsonPath("$.xpIntoLevel").value(50)).andExpect(jsonPath("$.xpForNextLevel").value(300))
				.andExpect(jsonPath("$.currentStreak").value(1)).andExpect(jsonPath("$.longestStreak").value(1))
				.andExpect(jsonPath("$.played").value(1)).andExpect(jsonPath("$.correct").value(1));
		call(get("/api/me"), t).andExpect(jsonPath("$.xp").value(150)).andExpect(jsonPath("$.level").value(2))
				.andExpect(jsonPath("$.currentStreak").value(1));
	}

	@Test
	void aSlowerAnswerEarnsASmallerBonus() throws Exception {
		LocalDate[] d = days(Difficulty.MEDIUM, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		clock.advance(Duration.ofSeconds(60));
		answerIndex(t, 1).andExpect(jsonPath("$.result.points").value(250));
	}

	@Test
	void anAnswerInTheGraceWindowGetsNoBonus() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		clock.advance(Duration.ofSeconds(91));
		answerIndex(t, 1).andExpect(jsonPath("$.result.correct").value(true))
				.andExpect(jsonPath("$.result.points").value(100));
	}

	@Test
	void aWrongAnswerEarnsNothingButKeepsTheStreakAlive() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		answerIndex(t, 0).andExpect(jsonPath("$.result.correct").value(false))
				.andExpect(jsonPath("$.result.points").value(0));
		stats(t).andExpect(jsonPath("$.xp").value(0)).andExpect(jsonPath("$.currentStreak").value(1))
				.andExpect(jsonPath("$.played").value(1)).andExpect(jsonPath("$.correct").value(0));
	}

	@Test
	void aTimeoutEarnsNothingAndDoesNotExtendTheStreak() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		clock.advance(Duration.ofSeconds(200));
		// Reading the state finalises the expired attempt.
		call(get("/api/daily"), t).andExpect(jsonPath("$.result.timedOut").value(true))
				.andExpect(jsonPath("$.result.points").value(0));
		stats(t).andExpect(jsonPath("$.xp").value(0)).andExpect(jsonPath("$.currentStreak").value(0))
				.andExpect(jsonPath("$.played").value(1));
		// Reading again must not count it twice.
		call(get("/api/daily"), t).andExpect(status().isOk());
		stats(t).andExpect(jsonPath("$.played").value(1));
	}

	@Test
	void aLateAnswerIsAlsoAnUncreditedTimeout() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		clock.advance(Duration.ofSeconds(500));
		answerIndex(t, 1).andExpect(jsonPath("$.result.correct").value(false))
				.andExpect(jsonPath("$.result.points").value(0));
		stats(t).andExpect(jsonPath("$.xp").value(0)).andExpect(jsonPath("$.currentStreak").value(0));
	}

	@Test
	void theClientCannotSupplyAScore() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		clock.advance(Duration.ofSeconds(90));
		answer(t, "{\"answer\":\"0\",\"points\":999999,\"xp\":999999,\"correct\":true,\"score\":999999,"
				+ "\"streak\":99,\"level\":99}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.correct").value(false))
				.andExpect(jsonPath("$.result.points").value(0));
		stats(t).andExpect(jsonPath("$.xp").value(0)).andExpect(jsonPath("$.level").value(1))
				.andExpect(jsonPath("$.currentStreak").value(1));
	}

	@Test
	void consecutiveDaysBuildAStreakAndMissingADayBreaksIt() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 6);
		String t = register();
		// Days 0, 1, 2 in a row.
		for (int i = 0; i < 3; i++) {
			goTo(d[i]);
			start(t);
			answerIndex(t, 1).andExpect(status().isOk());
			stats(t).andExpect(jsonPath("$.currentStreak").value(i + 1)).andExpect(jsonPath("$.longestStreak").value(i + 1));
		}
		// Skip day 3 entirely. On day 4 the old streak is still not shown as alive...
		goTo(d[4]);
		stats(t).andExpect(jsonPath("$.currentStreak").value(0)).andExpect(jsonPath("$.longestStreak").value(3));
		// ...and playing restarts it at 1 while the best stays 3.
		start(t);
		answerIndex(t, 1).andExpect(status().isOk());
		stats(t).andExpect(jsonPath("$.currentStreak").value(1)).andExpect(jsonPath("$.longestStreak").value(3))
				.andExpect(jsonPath("$.played").value(4));
		goTo(d[5]);
		start(t);
		answerIndex(t, 1).andExpect(status().isOk());
		stats(t).andExpect(jsonPath("$.currentStreak").value(2));
	}

	@Test
	void theStreakStaysAliveUntilTheEndOfTheNextUtcDay() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 3);
		String t = register();
		goTo(d[0]);
		start(t);
		answerIndex(t, 1);
		// 23:59:59 the next day: still alive. One second later (two days after the game): gone.
		clock.set(d[1].atTime(23, 59, 59).toInstant(ZoneOffset.UTC));
		stats(t).andExpect(jsonPath("$.currentStreak").value(1));
		clock.set(d[2].atStartOfDay().toInstant(ZoneOffset.UTC));
		stats(t).andExpect(jsonPath("$.currentStreak").value(0));
		call(get("/api/me"), t).andExpect(jsonPath("$.currentStreak").value(0));
	}

	@Test
	void anAttemptStartedBeforeMidnightCountsForTheDayItBelongsTo() throws Exception {
		LocalDate[] d = days(Difficulty.HARD, 2);
		String t = register();
		clock.set(d[0].atTime(23, 59, 30).toInstant(ZoneOffset.UTC));
		start(t);
		clock.advance(Duration.ofSeconds(60)); // now just after midnight, on d[1]
		answerIndex(t, 1).andExpect(jsonPath("$.result.correct").value(true));
		// The attempt belongs to d[0]; playing d[1] immediately afterwards extends the streak to 2.
		start(t);
		answerIndex(t, 1).andExpect(status().isOk());
		stats(t).andExpect(jsonPath("$.currentStreak").value(2)).andExpect(jsonPath("$.played").value(2));
	}

	@Test
	void concurrentAnswersCreditTheAttemptExactlyOnce() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String t = register();
		start(t);
		ExecutorService pool = Executors.newFixedThreadPool(8);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				results.add(pool.submit(() -> answerIndex(t, 1).andReturn().getResponse().getStatus()));
			}
			int ok = 0;
			for (Future<Integer> f : results) {
				if (f.get() == 200) {
					ok++;
				}
			}
			assertThat(ok).isEqualTo(1);
		}
		finally {
			pool.shutdownNow();
		}
		stats(t).andExpect(jsonPath("$.xp").value(150)).andExpect(jsonPath("$.played").value(1))
				.andExpect(jsonPath("$.correct").value(1)).andExpect(jsonPath("$.currentStreak").value(1));
	}

	@Test
	void playersDoNotShareProgress() throws Exception {
		LocalDate[] d = days(Difficulty.EASY, 1);
		goTo(d[0]);
		String a = register();
		String b = register();
		start(a);
		answerIndex(a, 1);
		stats(a).andExpect(jsonPath("$.xp").value(150));
		stats(b).andExpect(jsonPath("$.xp").value(0)).andExpect(jsonPath("$.played").value(0));
	}
}
