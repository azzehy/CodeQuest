package com.codequest.backend;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.codequest.backend.challenge.ChallengeDetail;
import com.codequest.backend.challenge.ChallengeInput;
import com.codequest.backend.challenge.ChallengeService;
import com.codequest.backend.challenge.ChallengeType;
import com.codequest.backend.challenge.Difficulty;
import com.codequest.backend.daily.DailyService;
import com.codequest.backend.player.PlayerService;
import com.codequest.backend.scoring.ScoringService;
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
import org.springframework.jdbc.core.simple.JdbcClient;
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
@Import({ TestcontainersConfig.class, LeaderboardIntegrationTest.ClockConfig.class })
class LeaderboardIntegrationTest {

	@TestConfiguration(proxyBeanMethods = false)
	static class ClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock();
		}
	}

	private static final String PASSWORD = "correct-horse-battery";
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
	@Autowired
	JdbcClient jdbc;

	private static String unique() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

	private String board(String token, String query) throws Exception {
		return call(get("/api/leaderboard" + query), token).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
	}

	// ---- validation ----

	@Test
	void requiresAuthentication() throws Exception {
		mvc.perform(get("/api/leaderboard?scope=daily")).andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsBadQueries() throws Exception {
		String t = register();
		for (String q : List.of("?scope=weekly", "?scope=daily&page=-1", "?scope=daily&size=0",
				"?scope=daily&size=101", "?scope=all-time&page=abc")) {
			call(get("/api/leaderboard" + q), t).andExpect(status().isBadRequest());
		}
	}

	@Test
	void scopeDefaultsToDailyAndIsCaseInsensitive() throws Exception {
		String t = register();
		call(get("/api/leaderboard"), t).andExpect(jsonPath("$.scope").value("daily"));
		call(get("/api/leaderboard?scope=ALL-TIME"), t).andExpect(jsonPath("$.scope").value("all-time"));
	}

	// ---- all-time, on a seeded dataset ----

	record Seeded(UUID id, String username, int xp) {
	}

	@Test
	void allTimeRanksAreCorrectAcrossPagesOnALargeSeededDataset() throws Exception {
		Random random = new Random(42);
		for (int i = 0; i < 260; i++) {
			UUID id = UUID.randomUUID();
			// Few distinct values on purpose, so many players tie.
			int xp = random.nextInt(40) * 25;
			jdbc.sql("insert into player (id, username, email, password_hash) values (:i, :u, :e, 'x')")
					.param("i", id).param("u", "seed_" + unique()).param("e", unique() + "@seed.test").update();
			jdbc.sql("insert into player_progress (player_id, xp, level, played_count) values (:i, :xp, :lvl, :pc)")
					.param("i", id).param("xp", xp).param("lvl", ScoringService.levelFor(xp))
					.param("pc", xp > 0 ? 1 : 0).update();
		}
		String viewer = register();

		// The expectation is computed independently in Java from the raw table.
		List<Seeded> ranked = jdbc.sql("""
				select pr.player_id, p.username, pr.xp from player_progress pr join player p on p.id = pr.player_id
				where pr.xp > 0""")
				.query((rs, i) -> new Seeded(rs.getObject(1, UUID.class), rs.getString(2), rs.getInt(3))).list();
		ranked.sort(Comparator.comparingInt(Seeded::xp).reversed());
		assertThat(ranked.size()).isGreaterThan(200);

		int size = 37;
		List<String> seenNames = new ArrayList<>();
		int previousScore = Integer.MAX_VALUE;
		int pages = (ranked.size() + size - 1) / size;
		for (int page = 0; page < pages + 1; page++) {
			String json = board(viewer, "?scope=all-time&page=" + page + "&size=" + size);
			assertThat((int) JsonPath.read(json, "$.total")).isEqualTo(ranked.size());
			int count = JsonPath.read(json, "$.entries.length()");
			if (page == pages) {
				assertThat(count).isZero(); // one page past the end is empty, not an error
				break;
			}
			assertThat(count).isEqualTo(Math.min(size, ranked.size() - page * size));
			for (int i = 0; i < count; i++) {
				int score = JsonPath.read(json, "$.entries[" + i + "].score");
				int rank = JsonPath.read(json, "$.entries[" + i + "].rank");
				String name = JsonPath.read(json, "$.entries[" + i + "].username");
				int expectedRank = 1 + (int) ranked.stream().filter(s -> s.xp() > score).count();
				assertThat(rank).as("rank of %s with %d xp", name, score).isEqualTo(expectedRank);
				assertThat(score).isLessThanOrEqualTo(previousScore);
				previousScore = score;
				assertThat((int) JsonPath.read(json, "$.entries[" + i + "].level"))
						.isEqualTo(ScoringService.levelFor(score));
				seenNames.add(name);
			}
		}
		// Every ranked player appears exactly once across the pages.
		Set<String> expectedNames = new HashSet<>();
		ranked.forEach(s -> expectedNames.add(s.username()));
		assertThat(seenNames).hasSize(ranked.size()).containsExactlyInAnyOrderElementsOf(expectedNames);
	}

	@Test
	void allTimeShowsMyOwnRankEvenOffThePage() throws Exception {
		String me = register();
		String name = JsonPath.read(call(get("/api/me"), me).andReturn().getResponse().getContentAsString(),
				"$.username");
		// Not ranked until the player has scored.
		call(get("/api/leaderboard?scope=all-time&size=1"), me).andExpect(jsonPath("$.me").doesNotExist());

		jdbc.sql("update player_progress set xp = 1000000, level = :l, played_count = 1 where player_id = "
				+ "(select id from player where username = :u)")
				.param("l", ScoringService.levelFor(1000000)).param("u", name).update();
		call(get("/api/leaderboard?scope=all-time&size=1&page=5"), me).andExpect(jsonPath("$.me.rank").value(1))
				.andExpect(jsonPath("$.me.score").value(1000000))
				.andExpect(jsonPath("$.entries.length()").value(1))
				.andExpect(jsonPath("$.entries[0].you").value(false));
		call(get("/api/leaderboard?scope=all-time&size=1"), me).andExpect(jsonPath("$.entries[0].username").value(name))
				.andExpect(jsonPath("$.entries[0].you").value(true));
	}

	@Test
	void theBoardNeverExposesEmailsOrPasswordHashes() throws Exception {
		String json = board(register(), "?scope=all-time&size=100");
		assertThat(json).doesNotContain("@").doesNotContain("password").doesNotContain("email");
	}

	// ---- daily, after concurrent submissions ----

	private LocalDate scheduledDay() {
		UUID admin = admin();
		UUID reviewer = admin();
		ChallengeDetail c = challenges.create(admin, new ChallengeInput("Board " + unique(), "board-test",
				Difficulty.EASY, ChallengeType.MULTIPLE_CHOICE, mapper.readTree(MC)));
		challenges.review(c.id(), reviewer);
		challenges.publish(c.id());
		LocalDate day = LocalDate.of(2500, 1, 1).plusDays(Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000));
		clock.set(day.minusDays(1).atTime(12, 0).toInstant(ZoneOffset.UTC));
		daily.schedule(day, c.id());
		clock.set(day.atTime(12, 0).toInstant(ZoneOffset.UTC));
		return day;
	}

	private UUID admin() {
		String name = "adm_" + unique();
		players.ensureAdmin(name, name + "@example.com", PASSWORD);
		return players.authenticate(name, PASSWORD).orElseThrow().id();
	}

	@Test
	void dailyBoardIsCorrectAfterConcurrentSubmissions() throws Exception {
		scheduledDay();
		int early = 12, late = 12, wrong = 6;
		List<String> earlyTokens = new ArrayList<>(), lateTokens = new ArrayList<>(), wrongTokens = new ArrayList<>();
		for (int i = 0; i < early; i++) earlyTokens.add(register());
		for (int i = 0; i < late; i++) lateTokens.add(register());
		for (int i = 0; i < wrong; i++) wrongTokens.add(register());

		// The "early" group starts 30 s before the others, so on a simultaneous submit its time bonus is smaller.
		for (String t : earlyTokens) call(post("/api/daily/start"), t).andExpect(status().isOk());
		clock.advance(Duration.ofSeconds(30));
		for (String t : lateTokens) call(post("/api/daily/start"), t).andExpect(status().isOk());
		for (String t : wrongTokens) call(post("/api/daily/start"), t).andExpect(status().isOk());

		ExecutorService pool = Executors.newFixedThreadPool(16);
		try {
			List<Future<?>> futures = new ArrayList<>();
			for (String t : earlyTokens) futures.add(pool.submit(() -> submit(t, 1)));
			for (String t : lateTokens) futures.add(pool.submit(() -> submit(t, 1)));
			for (String t : wrongTokens) futures.add(pool.submit(() -> submit(t, 0)));
			for (Future<?> f : futures) f.get();
		}
		finally {
			pool.shutdownNow();
		}

		String viewer = register();
		String json = board(viewer, "?scope=daily&size=100");
		// Late starters answered at once (150); early starters had waited 30 s of 90 (100 + 33).
		assertThat((int) JsonPath.read(json, "$.total")).isEqualTo(early + late);
		List<Integer> scores = JsonPath.read(json, "$.entries[*].score");
		List<Integer> ranks = JsonPath.read(json, "$.entries[*].rank");
		assertThat(scores.subList(0, late)).containsOnly(150);
		assertThat(scores.subList(late, early + late)).containsOnly(133);
		assertThat(ranks.subList(0, late)).containsOnly(1);
		assertThat(ranks.subList(late, early + late)).containsOnly(late + 1);
		call(get("/api/leaderboard?scope=daily"), viewer).andExpect(jsonPath("$.me").doesNotExist());

		// A wrong answer is not on the board, and a winner sees their own rank.
		call(get("/api/leaderboard?scope=daily"), wrongTokens.get(0)).andExpect(jsonPath("$.me").doesNotExist());
		call(get("/api/leaderboard?scope=daily"), earlyTokens.get(0)).andExpect(jsonPath("$.me.rank").value(late + 1))
				.andExpect(jsonPath("$.me.score").value(133));
		call(get("/api/leaderboard?scope=daily"), lateTokens.get(0)).andExpect(jsonPath("$.me.rank").value(1));

		// Paging gives the same rows without gaps or repeats.
		Set<String> names = new HashSet<>();
		for (int page = 0; page < 5; page++) {
			List<String> pageNames = JsonPath.read(board(viewer, "?scope=daily&size=5&page=" + page),
					"$.entries[*].username");
			names.addAll(pageNames);
		}
		assertThat(names).hasSize(early + late);
	}

	private void submit(String token, int index) {
		try {
			call(post("/api/daily/answer").contentType(MediaType.APPLICATION_JSON)
					.content("{\"answer\":\"%d\"}".formatted(index)), token).andExpect(status().isOk());
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void dailyBoardIsEmptyWhenNobodyHasPlayed() throws Exception {
		scheduledDay();
		call(get("/api/leaderboard?scope=daily"), register()).andExpect(jsonPath("$.total").value(0))
				.andExpect(jsonPath("$.entries.length()").value(0)).andExpect(jsonPath("$.me").doesNotExist());
	}
}
