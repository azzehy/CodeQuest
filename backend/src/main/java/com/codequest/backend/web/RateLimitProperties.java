package com.codequest.backend.web;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param authPerMinute    login, register and refresh requests per client IP
 * @param playPerMinute    daily start and answer requests per signed-in player
 * @param trustProxyHeader read the client IP from X-Real-IP (set by the bundled nginx). Only enable this when the
 *                         backend is reachable solely through that proxy, otherwise clients can spoof the header.
 */
@ConfigurationProperties("app.rate-limit")
public record RateLimitProperties(
		@DefaultValue("true") boolean enabled,
		@DefaultValue("10") int authPerMinute,
		@DefaultValue("30") int playPerMinute,
		@DefaultValue("false") boolean trustProxyHeader) {
}
