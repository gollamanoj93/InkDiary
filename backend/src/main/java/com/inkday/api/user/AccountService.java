package com.inkday.api.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

import com.inkday.api.common.BadRequestException;
import com.inkday.api.config.InkdayProperties;
import com.inkday.api.document.DocumentService;
import com.inkday.api.mail.MailSender;
import com.inkday.api.user.AccountToken.Purpose;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Account self-service: password reset and email verification by emailed link, and deleting an
 * account with everything in it. Links carry a random 256-bit secret; only its SHA-256 hash is
 * stored, each link works once, and reset links expire after 30 minutes.
 */
@Service
@Transactional
public class AccountService {

	static final Duration RESET_TTL = Duration.ofMinutes(30);

	static final Duration VERIFY_TTL = Duration.ofHours(48);

	/** At most one verification email per minute, so the resend button can't be used to spam. */
	private static final Duration RESEND_GAP = Duration.ofMinutes(1);

	private static final Pattern TOKEN_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{43}$");

	private static final Logger log = LoggerFactory.getLogger(AccountService.class);

	private final AppUserRepository users;

	private final AccountTokenRepository tokens;

	private final DeviceSessionRepository devices;

	private final PasswordEncoder passwordEncoder;

	private final MailSender mail;

	private final DocumentService documents;

	private final ObjectProvider<FindByIndexNameSessionRepository<?>> webSessions;

	private final String webUrl;

	private final SecureRandom random = new SecureRandom();

	AccountService(AppUserRepository users, AccountTokenRepository tokens, DeviceSessionRepository devices,
			PasswordEncoder passwordEncoder, MailSender mail, DocumentService documents,
			ObjectProvider<FindByIndexNameSessionRepository<?>> webSessions, InkdayProperties properties) {
		this.users = users;
		this.tokens = tokens;
		this.devices = devices;
		this.passwordEncoder = passwordEncoder;
		this.mail = mail;
		this.documents = documents;
		this.webSessions = webSessions;
		this.webUrl = properties.links().webUrl().strip().replaceAll("/+$", "");
	}

	// --- Password reset ---

	/**
	 * Emails a reset link if the address has an account. Says nothing either way, so the form can't
	 * be used to find out who has an account.
	 */
	public void requestPasswordReset(String email) {
		this.users.findByEmail(AuthService.normalizeEmail(email)).ifPresent(user -> {
			String token = newToken(user.getId(), Purpose.RESET_PASSWORD, RESET_TTL);
			afterCommit(() -> this.mail.send(user.getEmail(), "Reset your Inkfold password", """
					Hi %s,

					Someone asked to reset the password for your Inkfold account. If it was you, choose a new
					password here (the link works once, for 30 minutes):

					%s/reset-password?token=%s

					If it wasn't you, ignore this email: your password stays the same.
					""".formatted(user.getDisplayName(), this.webUrl, token)));
		});
	}

	/** Sets a new password from a reset link and signs the account out everywhere. */
	public void resetPassword(String token, String newPassword) {
		AccountToken link = redeem(token, Purpose.RESET_PASSWORD,
				"This reset link has expired or was already used. Ask for a new one.");
		AppUser user = this.users.findById(link.getUserId())
			.orElseThrow(() -> new BadRequestException("This reset link is no longer valid."));
		AuthService.checkPassword(user.getEmail(), newPassword);
		user.changePasswordHash(this.passwordEncoder.encode(newPassword));
		// Opening the emailed link proves the address is theirs.
		user.markEmailVerified();
		this.devices.deleteByUser(user.getId());
		String email = user.getEmail();
		afterCommit(() -> endWebSessions(email));
		log.info("Password reset for account {}", user.getId());
	}

	// --- Email verification ---

	/** Emails a verification link to a new or unverified account. */
	public void sendVerification(UUID userId) {
		AppUser user = this.users.findById(userId).orElse(null);
		if (user == null || user.isEmailVerified()) {
			return;
		}
		boolean sentRecently = this.tokens.findFirstByUserIdAndPurposeOrderByCreatedAtDesc(userId, Purpose.VERIFY_EMAIL)
			.map(last -> last.getCreatedAt().isAfter(Instant.now().minus(RESEND_GAP)))
			.orElse(false);
		if (sentRecently) {
			throw new BadRequestException("We just sent a link. Check your inbox (and spam folder), or try again in a minute.");
		}
		String token = newToken(userId, Purpose.VERIFY_EMAIL, VERIFY_TTL);
		afterCommit(() -> this.mail.send(user.getEmail(), "Confirm your email for Inkfold", """
				Hi %s,

				Confirm this is your email address, so you can reset your password if you ever forget it:

				%s/verify-email?token=%s

				The link works for 48 hours. If you didn't create an Inkfold account, ignore this email.
				""".formatted(user.getDisplayName(), this.webUrl, token)));
	}

	public void verifyEmail(String token) {
		AccountToken link = redeem(token, Purpose.VERIFY_EMAIL,
				"This confirmation link has expired or was already used. Send a new one from your account page.");
		this.users.findById(link.getUserId()).ifPresent(AppUser::markEmailVerified);
	}

	// --- Deleting the account ---

	/**
	 * Deletes the account and everything in it: entries, contacts, documents and their files, share
	 * links and every sign-in. Asks for the password again so a borrowed phone or open tab can't do it.
	 */
	public void deleteAccount(UUID userId, String password) {
		AppUser user = this.users.findById(userId).orElseThrow(() -> new AccessDeniedException("No account"));
		if (!this.passwordEncoder.matches(password, user.getPasswordHash())) {
			throw new BadRequestException("That password isn’t right.");
		}
		String email = user.getEmail();
		// Rows go with the account (ON DELETE CASCADE); files and web sign-ins once that's committed.
		this.users.delete(user);
		this.documents.deleteAllFilesAfterCommit(userId);
		afterCommit(() -> endWebSessions(email));
		log.info("Account {} deleted at the owner's request", userId);
	}

	/** Removes expired links every hour. */
	@Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT2M")
	public void purgeExpiredLinks() {
		this.tokens.deleteExpired(Instant.now());
	}

	// --- Helpers ---

	private String newToken(UUID userId, Purpose purpose, Duration ttl) {
		// One live link per purpose: asking again replaces the previous one.
		this.tokens.deleteByUserAndPurpose(userId, purpose);
		byte[] secret = new byte[32];
		this.random.nextBytes(secret);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
		this.tokens.save(new AccountToken(userId, purpose, sha256Hex(token), Instant.now().plus(ttl)));
		return token;
	}

	private AccountToken redeem(String token, Purpose purpose, String problem) {
		if (token == null || !TOKEN_PATTERN.matcher(token).matches()) {
			throw new BadRequestException(problem);
		}
		AccountToken link = this.tokens.findByTokenHashAndPurposeAndExpiresAtAfter(sha256Hex(token), purpose, Instant.now())
			.orElseThrow(() -> new BadRequestException(problem));
		this.tokens.delete(link);
		return link;
	}

	/** Ends the person's website sign-ins (only when they're kept in the database, i.e. production). */
	private void endWebSessions(String email) {
		FindByIndexNameSessionRepository<?> repository = this.webSessions.getIfAvailable();
		if (repository != null) {
			repository.findByPrincipalName(email).keySet().forEach(repository::deleteById);
		}
	}

	private static void afterCommit(Runnable action) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					action.run();
				}
			});
		}
		else {
			action.run();
		}
	}

	static String sha256Hex(String value) {
		try {
			return HexFormat.of()
				.formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
