package com.codequest.backend.challenge;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;

/** Collects problems while checking a content object so authors see all of them at once. */
final class ContentChecker {

	private final List<String> problems = new ArrayList<>();
	private final JsonNode content;

	ContentChecker(JsonNode content, Set<String> allowedFields) {
		this.content = content;
		if (content == null || !content.isObject()) {
			problems.add("content must be a JSON object");
			return;
		}
		for (String name : content.propertyNames()) {
			if (!allowedFields.contains(name)) {
				problems.add("unknown field '" + name + "'");
			}
		}
	}

	private boolean isObject() {
		return content != null && content.isObject();
	}

	String text(String field, boolean required, int maxLength) {
		if (!isObject()) {
			return null;
		}
		JsonNode node = content.get(field);
		if (node == null || node.isNull()) {
			if (required) {
				problems.add("'" + field + "' is required");
			}
			return null;
		}
		if (!node.isString()) {
			problems.add("'" + field + "' must be a string");
			return null;
		}
		String value = node.stringValue();
		if (required && value.isBlank()) {
			problems.add("'" + field + "' must not be blank");
		}
		if (value.length() > maxLength) {
			problems.add("'" + field + "' must be at most " + maxLength + " characters");
		}
		return value;
	}

	JsonNode field(String name) {
		return isObject() ? content.get(name) : null;
	}

	void problem(String message) {
		problems.add(message);
	}

	void throwIfAny() {
		if (!problems.isEmpty()) {
			throw new InvalidChallengeContentException(problems);
		}
	}
}
