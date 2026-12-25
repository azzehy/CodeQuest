package com.codequest.backend.web;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Browser origins allowed to call the API cross-origin. Empty by default: the bundled frontend reaches the API through
 * the same-origin nginx proxy and needs no CORS. Set it only if the UI is served from a different origin.
 */
@ConfigurationProperties("app.cors")
public record CorsProperties(@DefaultValue List<String> allowedOrigins) {
}
