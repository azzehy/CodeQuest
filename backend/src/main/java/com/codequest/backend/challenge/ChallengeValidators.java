package com.codequest.backend.challenge;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Looks up the validator for a challenge type; fails at startup if a type has none. */
@Component
class ChallengeValidators {

	private final Map<ChallengeType, ChallengeValidator> byType = new EnumMap<>(ChallengeType.class);

	ChallengeValidators(List<ChallengeValidator> validators) {
		for (ChallengeValidator v : validators) {
			if (byType.put(v.type(), v) != null) {
				throw new IllegalStateException("Two validators registered for " + v.type());
			}
		}
		for (ChallengeType type : ChallengeType.values()) {
			if (!byType.containsKey(type)) {
				throw new IllegalStateException("No validator registered for " + type);
			}
		}
	}

	ChallengeValidator get(ChallengeType type) {
		return byType.get(type);
	}
}
