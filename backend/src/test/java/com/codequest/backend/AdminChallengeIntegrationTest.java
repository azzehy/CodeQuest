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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class AdminChallengeIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery";
	private static final String MC = """
			{"title":"%s","category":"Git","difficulty":"EASY","type":"MULTIPLE_CHOICE",
			 "content":{"question":"Which?","options":["a","b","c"],"correctIndex":1,"explanation":"Because b."}}""";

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
		return login(name);
	}

	private String playerToken() throws Exception {
		String name = "plr_" + unique();
		ResultActions reg = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"username":"%s","email":"%s@example.com","password":"%s"}""".formatted(name, name, PASSWORD)))
				.andExpect(status().isCreated());
		return JsonPath.read(reg.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private String login(String name) throws Exception {
		ResultActions res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"login":"%s","password":"%s"}""".formatted(name, PASSWORD))).andExpect(status().isOk());
		return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

	private ResultActions call(MockHttpServletRequestBuilder request, String token) throws Exception {
		return mvc.perform(request.header("Authorization", "Bearer " + token));
	}

	private ResultActions json(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
		return call(request.contentType(MediaType.APPLICATION_JSON).content(body), token);
	}

	private String createDraft(String token, String title) throws Exception {
		ResultActions created = json(post("/api/admin/challenges"), token, MC.formatted(title))
				.andExpect(status().isCreated());
		return JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id");
	}

	@Test
	void adminEndpointsRejectAnonymousAndPlayers() throws Exception {
		mvc.perform(get("/api/admin/challenges")).andExpect(status().isUnauthorized());
		call(get("/api/admin/challenges"), playerToken()).andExpect(status().isForbidden());
		json(post("/api/admin/challenges"), playerToken(), MC.formatted("x")).andExpect(status().isForbidden());
	}

	@Test
	void adminCanCreateAndReadADraft() throws Exception {
		String token = adminToken();
		String id = createDraft(token, "Draft " + unique());

		call(get("/api/admin/challenges/" + id), token)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.category").value("git"))
				.andExpect(jsonPath("$.content.correctIndex").value(1))
				.andExpect(jsonPath("$.reviewerId").doesNotExist());
	}

	@Test
	void invalidContentIsRejectedWithEveryProblemListed() throws Exception {
		String body = """
				{"title":"Bad","category":"git","difficulty":"EASY","type":"MULTIPLE_CHOICE",
				 "content":{"question":"","options":["a"],"correctIndex":9}}""";
		json(post("/api/admin/challenges"), adminToken(), body)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.problems").isArray())
				.andExpect(jsonPath("$.problems", hasItem("'explanation' is required")));
	}

	@Test
	void missingFieldsAreRejected() throws Exception {
		json(post("/api/admin/challenges"), adminToken(), "{\"title\":\"x\"}").andExpect(status().isBadRequest());
	}

	@Test
	void fullReviewWorkflowNeedsASecondAdmin() throws Exception {
		String author = adminToken();
		String reviewer = adminToken();
		String id = createDraft(author, "Workflow " + unique());

		// Cannot publish straight from draft, and the author cannot review their own work.
		call(post("/api/admin/challenges/" + id + "/publish"), reviewer).andExpect(status().isConflict());
		call(post("/api/admin/challenges/" + id + "/review"), author).andExpect(status().isForbidden());

		call(post("/api/admin/challenges/" + id + "/review"), reviewer)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REVIEWED"))
				.andExpect(jsonPath("$.reviewerId").isNotEmpty());
		call(post("/api/admin/challenges/" + id + "/publish"), reviewer)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLISHED"))
				.andExpect(jsonPath("$.publishedAt").isNotEmpty());

		// Published content is frozen and cannot be deleted; it can only be retired.
		json(put("/api/admin/challenges/" + id), author, MC.formatted("Renamed")).andExpect(status().isConflict());
		call(delete("/api/admin/challenges/" + id), author).andExpect(status().isConflict());
		call(post("/api/admin/challenges/" + id + "/retire"), author)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("RETIRED"));
		call(post("/api/admin/challenges/" + id + "/retire"), author).andExpect(status().isConflict());
	}

	@Test
	void editingAReviewedChallengeSendsItBackToDraft() throws Exception {
		String author = adminToken();
		String reviewer = adminToken();
		String id = createDraft(author, "Edit " + unique());
		call(post("/api/admin/challenges/" + id + "/review"), reviewer).andExpect(status().isOk());

		json(put("/api/admin/challenges/" + id), author, MC.formatted("Edited " + unique()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.reviewerId").doesNotExist());
	}

	@Test
	void reviewedChallengeCanBeSentBack() throws Exception {
		String author = adminToken();
		String reviewer = adminToken();
		String id = createDraft(author, "Back " + unique());
		call(post("/api/admin/challenges/" + id + "/send-back"), reviewer).andExpect(status().isConflict());
		call(post("/api/admin/challenges/" + id + "/review"), reviewer).andExpect(status().isOk());
		call(post("/api/admin/challenges/" + id + "/send-back"), reviewer)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DRAFT"));
	}

	@Test
	void onlyDraftsCanBeDeleted() throws Exception {
		String token = adminToken();
		String id = createDraft(token, "Delete " + unique());
		call(delete("/api/admin/challenges/" + id), token).andExpect(status().isNoContent());
		call(get("/api/admin/challenges/" + id), token).andExpect(status().isNotFound());
	}

	@Test
	void listFiltersByStatusAndCategory() throws Exception {
		String token = adminToken();
		String category = "cat" + unique();
		String body = MC.formatted("List " + unique()).replace("\"Git\"", "\"" + category + "\"");
		json(post("/api/admin/challenges"), token, body).andExpect(status().isCreated());
		json(post("/api/admin/challenges"), token, body).andExpect(status().isCreated());

		call(get("/api/admin/challenges").param("category", category).param("status", "DRAFT"), token)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(2)))
				.andExpect(jsonPath("$.totalItems").value(2));
		call(get("/api/admin/challenges").param("category", category).param("status", "PUBLISHED"), token)
				.andExpect(jsonPath("$.items", hasSize(0)));
		call(get("/api/admin/challenges").param("category", category).param("size", "1"), token)
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.totalItems").value(2));
	}

	@Test
	void authorsCanTryAnswersWithoutRecordingAnything() throws Exception {
		String token = adminToken();
		String id = createDraft(token, "Check " + unique());
		json(post("/api/admin/challenges/" + id + "/check"), token, "{\"answer\":\"1\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.correct").value(true))
				.andExpect(jsonPath("$.explanation").value("Because b."));
		json(post("/api/admin/challenges/" + id + "/check"), token, "{\"answer\":\"0\"}")
				.andExpect(jsonPath("$.correct").value(false));
	}

	@Test
	void unknownChallengeIsNotFound() throws Exception {
		call(get("/api/admin/challenges/" + UUID.randomUUID()), adminToken()).andExpect(status().isNotFound());
	}
}
