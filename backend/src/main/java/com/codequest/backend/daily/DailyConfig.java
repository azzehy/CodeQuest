package com.codequest.backend.daily;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableConfigurationProperties(DailyProperties.class)
class DailyConfig {

	private static final Logger log = LoggerFactory.getLogger(DailyConfig.class);

	/** At the start of every UTC day, make sure that day's event exists. Safe to run any number of times. */
	@Configuration
	@EnableScheduling
	@ConditionalOnProperty(name = "app.daily.scheduler-enabled", havingValue = "true", matchIfMissing = true)
	static class Scheduler {

		private final DailyService daily;
		private final Clock clock;

		Scheduler(DailyService daily, Clock clock) {
			this.daily = daily;
			this.clock = clock;
		}

		@Scheduled(cron = "0 0 0 * * *", zone = "UTC")
		void publishToday() {
			publish(daily, LocalDate.now(clock));
		}
	}

	/** Covers the case where the app was down at midnight. */
	@Bean
	@Order(20)
	@ConditionalOnProperty(name = "app.daily.startup-publish", havingValue = "true", matchIfMissing = true)
	ApplicationRunner publishOnStartup(DailyService daily, Clock clock) {
		return (ApplicationArguments args) -> publish(daily, LocalDate.now(clock));
	}

	private static void publish(DailyService daily, LocalDate date) {
		try {
			daily.ensureEventFor(date);
			log.info("Daily event for {} is ready", date);
		}
		catch (NoChallengeAvailableException ex) {
			log.warn("No published challenge available to create the daily event for {}", date);
		}
	}
}
