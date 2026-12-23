package com.codequest.backend.challenge;

import java.util.HashSet;
import java.util.Set;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Content: {question, snippet?, language?, options[2..6], correctIndex, explanation}.
 * The submitted answer is the zero-based option index as a string.
 */
@Component
class MultipleChoiceValidator implements ChallengeValidator {

	private static final Set<String> FIELDS =
			Set.of("question", "snippet", "language", "options", "correctIndex", "explanation");

	private final JsonMapper mapper;

	MultipleChoiceValidator(JsonMapper mapper) {
		this.mapper = mapper;
	}

	@Override
	public ChallengeType type() {
		return ChallengeType.MULTIPLE_CHOICE;
	}

	@Override
	public void checkContent(JsonNode content) {
		ContentChecker c = new ContentChecker(content, FIELDS);
		c.text("question", true, 1000);
		c.text("snippet", false, 5000);
		c.text("language", false, 30);
		c.text("explanation", true, 2000);

		JsonNode options = c.field("options");
		int optionCount = -1;
		if (options == null || !options.isArray()) {
			c.problem("'options' must be an array");
		}
		else {
			optionCount = options.size();
			if (optionCount < 2 || optionCount > 6) {
				c.problem("'options' must contain between 2 and 6 entries");
			}
			Set<String> seen = new HashSet<>();
			for (JsonNode option : options) {
				if (!option.isString() || option.stringValue().isBlank()) {
					c.problem("every option must be a non-blank string");
				}
				else {
					if (option.stringValue().length() > 300) {
						c.problem("options must be at most 300 characters");
					}
					if (!seen.add(option.stringValue().strip())) {
						c.problem("options must be unique");
					}
				}
			}
		}

		JsonNode correct = c.field("correctIndex");
		if (correct == null || !correct.isInt()) {
			c.problem("'correctIndex' must be an integer");
		}
		else if (optionCount >= 0 && (correct.intValue() < 0 || correct.intValue() >= optionCount)) {
			c.problem("'correctIndex' must point at an existing option");
		}
		c.throwIfAny();
	}

	@Override
	public JsonNode publicView(JsonNode content) {
		ObjectNode view = mapper.createObjectNode();
		for (String field : new String[] { "question", "snippet", "language", "options" }) {
			if (content.has(field)) {
				view.set(field, content.get(field));
			}
		}
		return view;
	}

	@Override
	public ValidationResult validate(JsonNode content, String submittedAnswer) {
		String explanation = content.get("explanation").stringValue();
		int correctIndex = content.get("correctIndex").intValue();
		String correctAnswer = String.valueOf(correctIndex);
		try {
			int chosen = Integer.parseInt(submittedAnswer == null ? "" : submittedAnswer.strip());
			return new ValidationResult(chosen == correctIndex, correctAnswer, explanation);
		}
		catch (NumberFormatException ex) {
			return new ValidationResult(false, correctAnswer, explanation);
		}
	}
}
