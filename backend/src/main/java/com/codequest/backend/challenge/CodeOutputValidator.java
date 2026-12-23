package com.codequest.backend.challenge;

import java.util.Set;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Content: {language, languageVersion, snippet, expectedOutput, explanation}.
 * Answers are compared with a precomputed expectedOutput (no code is ever executed), after
 * normalising line endings, trailing whitespace and surrounding blank lines. Matching stays
 * case-sensitive because case matters in program output.
 */
@Component
class CodeOutputValidator implements ChallengeValidator {

	private static final Set<String> FIELDS =
			Set.of("language", "languageVersion", "snippet", "expectedOutput", "explanation");

	private static final int MAX_ANSWER_LENGTH = 2000;

	private final JsonMapper mapper;

	CodeOutputValidator(JsonMapper mapper) {
		this.mapper = mapper;
	}

	@Override
	public ChallengeType type() {
		return ChallengeType.CODE_OUTPUT;
	}

	@Override
	public void checkContent(JsonNode content) {
		ContentChecker c = new ContentChecker(content, FIELDS);
		c.text("language", true, 30);
		c.text("languageVersion", true, 30);
		c.text("snippet", true, 5000);
		c.text("expectedOutput", true, MAX_ANSWER_LENGTH);
		c.text("explanation", true, 2000);
		c.throwIfAny();
	}

	@Override
	public JsonNode publicView(JsonNode content) {
		ObjectNode view = mapper.createObjectNode();
		for (String field : new String[] { "language", "languageVersion", "snippet" }) {
			view.set(field, content.get(field));
		}
		return view;
	}

	@Override
	public ValidationResult validate(JsonNode content, String submittedAnswer) {
		String explanation = content.get("explanation").stringValue();
		String expected = content.get("expectedOutput").stringValue();
		if (submittedAnswer == null || submittedAnswer.length() > MAX_ANSWER_LENGTH) {
			return new ValidationResult(false, expected, explanation);
		}
		boolean correct = normalize(expected).equals(normalize(submittedAnswer));
		return new ValidationResult(correct, expected, explanation);
	}

	static String normalize(String text) {
		String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
		StringBuilder out = new StringBuilder();
		for (String line : lines) {
			out.append(line.stripTrailing()).append('\n');
		}
		return out.toString().strip();
	}
}
