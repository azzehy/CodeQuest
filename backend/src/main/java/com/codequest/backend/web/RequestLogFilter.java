package com.codequest.backend.web;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an id (shown in every log line of that request and returned as X-Request-Id) and writes one
 * summary line per API call. It logs method, path, status and duration only: never query strings, headers or bodies,
 * so passwords and tokens cannot end up in the logs.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);
	/** Only well-formed incoming ids are kept; anything else could be used to forge log lines. */
	private static final Pattern SAFE_ID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String incoming = request.getHeader("X-Request-Id");
		String id = incoming != null && SAFE_ID.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
		MDC.put("requestId", id);
		response.setHeader("X-Request-Id", id);
		long start = System.nanoTime();
		try {
			chain.doFilter(request, response);
		}
		finally {
			long millis = (System.nanoTime() - start) / 1_000_000;
			String path = request.getRequestURI();
			if (path.startsWith("/api/")) {
				log.info("{} {} -> {} in {} ms", request.getMethod(), path, response.getStatus(), millis);
			}
			MDC.remove("requestId");
		}
	}
}
