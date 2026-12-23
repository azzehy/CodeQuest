package com.codequest.backend.daily;

import java.time.Duration;

import com.codequest.backend.challenge.Difficulty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Time to answer per difficulty, plus a small allowance for network latency. */
@ConfigurationProperties(prefix = "app.daily")
public record DailyProperties(
		@DefaultValue("90s") Duration easyLimit,
		@DefaultValue("120s") Duration mediumLimit,
		@DefaultValue("180s") Duration hardLimit,
		@DefaultValue("2s") Duration grace) {

	Duration limitFor(Difficulty difficulty) {
		return switch (difficulty) {
			case EASY -> easyLimit;
			case MEDIUM -> mediumLimit;
			case HARD -> hardLimit;
		};
	}
}
