package com.codequest.backend.web;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Throttles the endpoints worth abusing: credential guessing on /api/auth (per client IP) and answer or start
 * spamming on /api/daily (per signed-in player). Runs after bearer authentication so it can key on the player.
 */
public class RateLimitFilter extends OncePerRequestFilter {

	private static final Duration WINDOW = Duration.ofMinutes(1);

	private final RateLimitProperties props;
	private final TokenBuckets buckets;
	private final MeterRegistry meters;

	public RateLimitFilter(RateLimitProperties props, Clock clock, MeterRegistry meters) {
		this.props = props;
		this.buckets = new TokenBuckets(clock);
		this.meters = meters;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !props.enabled() || !HttpMethod.POST.matches(request.getMethod());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String path = request.getRequestURI();
		TokenBuckets.Decision decision = null;
		String rule = null;

		if (path.equals("/api/auth/login") || path.equals("/api/auth/register") || path.equals("/api/auth/refresh")) {
			rule = "auth";
			decision = buckets.tryAcquire("auth:" + clientIp(request), props.authPerMinute(), WINDOW);
		}
		else if (path.equals("/api/daily/answer") || path.equals("/api/daily/start")) {
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
				rule = "play";
				decision = buckets.tryAcquire("play:" + auth.getName(), props.playPerMinute(), WINDOW);
			}
		}

		if (decision != null && !decision.allowed()) {
			meters.counter("codequest.rate_limit.rejected", "rule", rule).increment();
			response.setStatus(429);
			response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
			response.setContentType("application/problem+json");
			response.getWriter().write("""
					{"type":"about:blank","title":"Too Many Requests","status":429,\
					"detail":"Too many requests. Try again in %d seconds."}""".formatted(decision.retryAfterSeconds()));
			return;
		}
		chain.doFilter(request, response);
	}

	private String clientIp(HttpServletRequest request) {
		if (props.trustProxyHeader()) {
			String forwarded = request.getHeader("X-Real-IP");
			if (forwarded != null && !forwarded.isBlank() && forwarded.length() <= 64) {
				return forwarded.trim();
			}
		}
		return request.getRemoteAddr();
	}
}
