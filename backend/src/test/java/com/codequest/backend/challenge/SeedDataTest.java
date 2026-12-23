package com.codequest.backend.challenge;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Guards the starter content: every entry must pass the same validation authors face. */
class SeedDataTest {

	private final JsonMapper mapper = JsonMapper.builder().build();
	private final ChallengeValidators validators = new ChallengeValidators(
			List.of(new MultipleChoiceValidator(mapper), new CodeOutputValidator(mapper)));

	@Test
	void seedFileHasOneHundredValidUniqueChallenges() throws IOException {
		List<ChallengeSeeder.SeedEntry> entries = ChallengeSeeder.readEntries(mapper);
		assertThat(entries).hasSize(100);

		Set<String> keys = new HashSet<>();
		Set<String> titles = new HashSet<>();
		for (ChallengeSeeder.SeedEntry e : entries) {
			assertThat(keys.add(e.key())).as("duplicate key %s", e.key()).isTrue();
			assertThat(titles.add(e.title())).as("duplicate title %s", e.title()).isTrue();
			validators.get(e.type()).checkContent(e.content());
		}
	}

	@Test
	void everyChallengeCanBeAnsweredCorrectlyAndWrongly() throws IOException {
		for (ChallengeSeeder.SeedEntry e : ChallengeSeeder.readEntries(mapper)) {
			ChallengeValidator validator = validators.get(e.type());
			String right = e.type() == ChallengeType.MULTIPLE_CHOICE
					? String.valueOf(e.content().get("correctIndex").intValue())
					: e.content().get("expectedOutput").stringValue();
			assertThat(validator.validate(e.content(), right).correct()).as(e.key()).isTrue();
			assertThat(validator.validate(e.content(), "definitely wrong answer").correct()).as(e.key()).isFalse();
		}
	}

	@Test
	void publicViewNeverLeaksTheAnswer() throws IOException {
		for (ChallengeSeeder.SeedEntry e : ChallengeSeeder.readEntries(mapper)) {
			String view = validators.get(e.type()).publicView(e.content()).toString();
			assertThat(view).as(e.key()).doesNotContain("explanation").doesNotContain("correctIndex")
					.doesNotContain("expectedOutput");
		}
	}
}
