package com.inkday.api.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

import com.inkday.api.common.Text;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-in tokens for the phone apps, where cookies don't work reliably across origins.
 * <ul>
 * <li>Access tokens are random 256-bit values that last 15 minutes and go in the Authorization header.</li>
 * <li>Refresh tokens last 60 days and are replaced on every use (rotation).</li>
 * <li>Only SHA-256 hashes are stored, so a database leak can't be turned into working tokens.</li>
 * <li>Presenting a refresh token that was already replaced means it was copied: that sign-in is revoked.</li>
 * </ul>
 */
@Service
@Transactional
public class TokenService {

	static final Duration ACCESS_TTL = Duration.ofMinutes(15);

	static final Duration REFRESH_TTL = Duration.ofDays(60);

	private static final Pattern TOKEN_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{43}$");

	private static final Logger log = LoggerFactory.getLogger(TokenService.class);

	private final DeviceSessionRepository sessions;

	private final AppUserRepository users;

	private final SecureRandom random = new SecureRandom();

	TokenService(DeviceSessionRepository sessions, AppUserRepository users) {
		this.sessions = sessions;
		this.users = users;
	}

	/** Tokens as handed to the app. They are never stored or logged in this form. */
	public record TokenPair(String accessToken, Instant accessTokenExpiresAt, String refreshToken,
			Instant refreshTokenExpiresAt) {

		@Override
		public String toString() {
			return "TokenPair[expires=" + this.accessTokenExpiresAt + "]";
		}
	}

	public record Refreshed(AppUser user, TokenPair tokens) {
	}

	/** Starts a new signed-in device for the user. */
	public TokenPair issue(AppUser user, String deviceName) {
		DeviceSession session = new DeviceSession(user.getId(), Text.clean(deviceName));
		TokenPair tokens = newTokens();
		session.rotate(hash(tokens.accessToken()), tokens.accessTokenExpiresAt(), hash(tokens.refreshToken()),
				tokens.refreshTokenExpiresAt());
		this.sessions.save(session);
		return tokens;
	}

	/**
	 * Swaps a refresh token for a new pair. A reused (already swapped) token revokes that sign-in.
	 * The revocation must be kept even though the request is rejected, hence no rollback.
	 */
	@Transactional(noRollbackFor = BadCredentialsException.class)
	public Refreshed refresh(String refreshToken) {
		if (!isWellFormed(refreshToken)) {
			throw new BadCredentialsException("Invalid refresh token");
		}
		String hash = hash(refreshToken);
		Instant now = Instant.now();
		DeviceSession session = this.sessions.findByRefreshHash(hash).orElse(null);
		if (session == null) {
			this.sessions.findByPreviousRefreshHash(hash).ifPresent(reused -> {
				log.warn("Refresh token reused for device session {}; revoking it", reused.getId());
				this.sessions.delete(reused);
			});
			throw new BadCredentialsException("Invalid refresh token");
		}
		if (session.getRefreshExpiresAt().isBefore(now)) {
			this.sessions.delete(session);
			throw new BadCredentialsException("Refresh token expired");
		}
		AppUser user = this.users.findById(session.getUserId()).orElseThrow(() -> new BadCredentialsException("No account"));
		TokenPair tokens = newTokens();
		session.rotate(hash(tokens.accessToken()), tokens.accessTokenExpiresAt(), hash(tokens.refreshToken()),
				tokens.refreshTokenExpiresAt());
		return new Refreshed(user, tokens);
	}

	/** The signed-in user for a valid, unexpired access token. */
	public Optional<AppUserPrincipal> authenticate(String accessToken) {
		if (!isWellFormed(accessToken)) {
			return Optional.empty();
		}
		Instant now = Instant.now();
		return this.sessions.findByAccessHash(hash(accessToken))
			.filter(session -> session.getAccessExpiresAt().isAfter(now))
			.flatMap(session -> {
				// Record activity at most every few minutes rather than writing on every request.
				if (session.getLastUsedAt().isBefore(now.minus(Duration.ofMinutes(5)))) {
					session.touch(now);
				}
				return this.users.findById(session.getUserId());
			})
			.map(user -> {
				AppUserPrincipal principal = new AppUserPrincipal(user);
				principal.eraseCredentials();
				return principal;
			});
	}

	/** Signs this device out by forgetting its tokens. */
	public void revoke(String accessToken) {
		if (isWellFormed(accessToken)) {
			this.sessions.findByAccessHash(hash(accessToken)).ifPresent(this.sessions::delete);
		}
	}

	/** Removes sign-ins whose refresh token has expired, every hour. */
	@Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT2M")
	public void purgeExpired() {
		this.sessions.deleteExpired(Instant.now());
	}

	private TokenPair newTokens() {
		Instant now = Instant.now();
		return new TokenPair(randomToken(), now.plus(ACCESS_TTL), randomToken(), now.plus(REFRESH_TTL));
	}

	private String randomToken() {
		byte[] bytes = new byte[32];
		this.random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static boolean isWellFormed(String token) {
		return token != null && TOKEN_PATTERN.matcher(token).matches();
	}

	static String hash(String token) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
