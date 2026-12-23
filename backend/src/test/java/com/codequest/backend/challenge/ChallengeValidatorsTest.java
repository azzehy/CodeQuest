package com.codequest.backend.challenge;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChallengeValidatorsTest {

	private final JsonMapper mapper = JsonMapper.builder().build();
	private final MultipleChoiceValidator mc = new MultipleChoiceValidator(mapper);
	private final CodeOutputValidator code = new CodeOutputValidator(mapper);

	private JsonNode json(String text) {
		return mapper.readTree(text);
	}

	private static final String MC = """
			{"question":"2+2?","options":["3","4","5"],"correctIndex":1,"explanation":"Basic maths."}""";

	private static final String CODE = """
			{"language":"python","languageVersion":"Python 3.11","snippet":"print(1)\\nprint(2)",
			 "expectedOutput":"1\\n2","explanation":"Prints two lines."}""";

	@Test
	void multipleChoiceAcceptsValidContent() {
		mc.checkContent(json(MC));
	}

	@Test
	void multipleChoiceReportsEveryProblem() {
		assertThatThrownBy(() -> mc.checkContent(json("""
				{"question":" ","options":["a","a"],"correctIndex":5,"extra":1}""")))
				.isInstanceOfSatisfying(InvalidChallengeContentException.class, ex -> assertThat(ex.getProblems())
						.anyMatch(p -> p.contains("'question' must not be blank"))
						.anyMatch(p -> p.contains("options must be unique"))
						.anyMatch(p -> p.contains("'correctIndex' must point at an existing option"))
						.anyMatch(p -> p.contains("unknown field 'extra'"))
						.anyMatch(p -> p.contains("'explanation' is required")));
	}

	@Test
	void multipleChoiceRejectsTooFewOptionsAndNonObjects() {
		assertThatThrownBy(() -> mc.checkContent(json("""
				{"question":"q","options":["only"],"correctIndex":0,"explanation":"e"}""")))
				.isInstanceOf(InvalidChallengeContentException.class);
		assertThatThrownBy(() -> mc.checkContent(json("[]"))).isInstanceOf(InvalidChallengeContentException.class);
		assertThatThrownBy(() -> mc.checkContent(null)).isInstanceOf(InvalidChallengeContentException.class);
	}

	@Test
	void multipleChoicePublicViewHidesTheAnswer() {
		JsonNode view = mc.publicView(json(MC));
		assertThat(view.has("options")).isTrue();
		assertThat(view.has("correctIndex")).isFalse();
		assertThat(view.has("explanation")).isFalse();
	}

	@Test
	void multipleChoiceScoresAnswers() {
		JsonNode content = json(MC);
		assertThat(mc.validate(content, "1").correct()).isTrue();
		assertThat(mc.validate(content, " 1 ").correct()).isTrue();
		assertThat(mc.validate(content, "0").correct()).isFalse();
		assertThat(mc.validate(content, "abc").correct()).isFalse();
		assertThat(mc.validate(content, null).correct()).isFalse();
		assertThat(mc.validate(content, "1").explanation()).isEqualTo("Basic maths.");
	}

	@Test
	void codeOutputAcceptsValidContentAndRejectsMissingFields() {
		code.checkContent(json(CODE));
		assertThatThrownBy(() -> code.checkContent(json("{\"language\":\"python\"}")))
				.isInstanceOfSatisfying(InvalidChallengeContentException.class,
						ex -> assertThat(ex.getProblems()).hasSizeGreaterThanOrEqualTo(4));
	}

	@Test
	void codeOutputPublicViewHidesTheExpectedOutput() {
		JsonNode view = code.publicView(json(CODE));
		assertThat(view.has("snippet")).isTrue();
		assertThat(view.has("expectedOutput")).isFalse();
		assertThat(view.has("explanation")).isFalse();
	}

	@Test
	void codeOutputNormalizesWhitespaceButNotCase() {
		JsonNode content = json(CODE);
		assertThat(code.validate(content, "1\n2").correct()).isTrue();
		assertThat(code.validate(content, "1\r\n2\r\n").correct()).isTrue();
		assertThat(code.validate(content, "  \n1  \n2   \n\n").correct()).isTrue();
		assertThat(code.validate(content, "1 2").correct()).isFalse();
		assertThat(code.validate(content, "").correct()).isFalse();
		assertThat(code.validate(content, null).correct()).isFalse();

		JsonNode cased = json("""
				{"language":"java","languageVersion":"Java 21","snippet":"x","expectedOutput":"True","explanation":"e"}""");
		assertThat(code.validate(cased, "true").correct()).isFalse();
		assertThat(code.validate(cased, "True").correct()).isTrue();
	}

	@Test
	void codeOutputRejectsAbsurdlyLongAnswers() {
		assertThat(code.validate(json(CODE), "1\n2" + "x".repeat(5000)).correct()).isFalse();
	}

	@Test
	void registryRequiresAValidatorForEveryType() {
		assertThatThrownBy(() -> new ChallengeValidators(java.util.List.of(mc)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("CODE_OUTPUT");
	}
}
