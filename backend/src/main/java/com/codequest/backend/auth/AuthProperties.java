package com.codequest.backend.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.jwt")
public record AuthProperties(
		String secret,
		@DefaultValue("15m") Duration accessTtl,
		@DefaultValue("30d") Duration refreshTtl) {

	public AuthProperties {
		if (secret == null || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
			throw new IllegalStateException(
					"app.jwt.secret (env JWT_SECRET) must be set and at least 32 bytes long");
		}
	}
}
