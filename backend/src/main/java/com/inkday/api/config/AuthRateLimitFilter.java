package com.inkday.api.config;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Slows down password guessing and sign-up abuse: each client IP may make a limited number of
 * sign-in and sign-up attempts per time window, after which it receives 429 Too Many Requests.
 * In-memory, which suits a single instance; use a shared store if the API is scaled out.
 */
class AuthRateLimitFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);

	/** Sign-in, sign-up, the emailed-link endpoints and account deletion (which checks the password). */
	private static final Set<String> LIMITED_PATHS = Set.of("/api/auth/login", "/api/auth/register",
			"/api/auth/token/login", "/api/auth/token/register", "/api/auth/password-reset",
			"/api/auth/password-reset/confirm", "/api/auth/verify-email", "/api/account/verify-email/resend",
			"/api/account/delete");

	private static final int MAX_TRACKED_CLIENTS = 10_000;

	private final int maxAttempts;

	private final Duration window;

	private final Clock clock;

	private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

	private final String clientIpHeader;

	AuthRateLimitFilter(InkdayProperties.Security settings) {
		this(settings.authAttempts(), settings.authWindow(), Clock.systemUTC(), settings.clientIpHeader());
	}

	AuthRateLimitFilter(int maxAttempts, Duration window, Clock clock, String clientIpHeader) {
		this.maxAttempts = maxAttempts;
		this.window = window;
		this.clock = clock;
		this.clientIpHeader = clientIpHeader;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !("POST".equals(request.getMethod()) && LIMITED_PATHS.contains(request.getRequestURI()));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String client = ClientAddress.of(request, this.clientIpHeader);
		if (!tryAcquire(client)) {
			log.warn("Rate limit reached for {} from {}", request.getRequestURI(), client);
			response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
			response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(this.window.toSeconds()));
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.getWriter().write("""
					{"type":"about:blank","title":"Too Many Requests","status":429,\
					"detail":"Too many attempts. Wait a few minutes and try again."}""");
			return;
		}
		chain.doFilter(request, response);
	}

	private boolean tryAcquire(String client) {
		Instant now = this.clock.instant();
		Instant cutoff = now.minus(this.window);
		if (this.attempts.size() > MAX_TRACKED_CLIENTS) {
			this.attempts.values().removeIf(times -> {
				synchronized (times) {
					return times.isEmpty() || times.peekLast().isBefore(cutoff);
				}
			});
		}
		Deque<Instant> times = this.attempts.computeIfAbsent(client, key -> new ArrayDeque<>());
		synchronized (times) {
			while (!times.isEmpty() && times.peekFirst().isBefore(cutoff)) {
				times.pollFirst();
			}
			if (times.size() >= this.maxAttempts) {
				return false;
			}
			times.addLast(now);
			return true;
		}
	}

}
