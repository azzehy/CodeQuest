package com.codequest.backend.challenge;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Loads the verified starter challenges from {@code seed/challenges.json}. Each entry has a stable
 * {@code key}, so restarts never create duplicates and a changed file only adds new entries.
 * Runs before the daily publisher (order 20), which needs a published challenge on a fresh database.
 */
@Order(10)
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
class ChallengeSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(ChallengeSeeder.class);
	static final String RESOURCE = "seed/challenges.json";

	private final ChallengeRepository challenges;
	private final ChallengeValidators validators;
	private final JsonMapper mapper;

	ChallengeSeeder(ChallengeRepository challenges, ChallengeValidators validators, JsonMapper mapper) {
		this.challenges = challenges;
		this.validators = validators;
		this.mapper = mapper;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		int added = 0;
		for (SeedEntry entry : readEntries(mapper)) {
			if (challenges.existsBySeedKey(entry.key())) {
				continue;
			}
			validators.get(entry.type()).checkContent(entry.content());
			challenges.save(Challenge.seed(entry.key(), entry.title(), entry.category().toLowerCase(),
					entry.difficulty(), entry.type(), mapper.writeValueAsString(entry.content())));
			added++;
		}
		if (added > 0) {
			log.info("Seeded {} challenges", added);
		}
	}

	static List<SeedEntry> readEntries(JsonMapper mapper) throws IOException {
		try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
			JsonNode root = mapper.readTree(in);
			return mapper.readerForListOf(SeedEntry.class).readValue(root);
		}
	}

	record SeedEntry(String key, String title, String category, Difficulty difficulty, ChallengeType type,
			JsonNode content) {
	}
}
