package com.inkday.api.user;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import com.inkday.api.common.BadRequestException;
import com.inkday.api.common.ConflictException;
import com.inkday.api.common.NotFoundException;
import com.inkday.api.sample.SampleDataService;
import com.inkday.api.user.AuthDtos.RegisterRequest;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	/** BCrypt only uses the first 72 bytes of a password; longer ones are refused rather than silently cut. */
	private static final int MAX_PASSWORD_BYTES = 72;

	private final AppUserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final SampleDataService sampleData;

	private final AccountService accounts;

	AuthService(AppUserRepository users, PasswordEncoder passwordEncoder, SampleDataService sampleData,
			AccountService accounts) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.sampleData = sampleData;
		this.accounts = accounts;
	}

	static String normalizeEmail(String email) {
		return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
	}

	/** Rules beyond the 12–72 character length checked on the request. */
	static void checkPassword(String email, String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new BadRequestException("That password is too long. Use at most 72 bytes.");
		}
		if (password.strip().equalsIgnoreCase(email)) {
			throw new BadRequestException("Choose a password that is different from your email address.");
		}
	}

	/** Creates the account with a hashed password and fills it with example entries around today. */
	@Transactional
	public AppUser register(RegisterRequest request) {
		String email = normalizeEmail(request.email());
		checkPassword(email, request.password());
		if (this.users.existsByEmail(email)) {
			throw new ConflictException("An account with this email already exists. Sign in instead.");
		}
		AppUser user = new AppUser(email, this.passwordEncoder.encode(request.password()), request.displayName().strip());
		// Example entries are added unless the person is bringing their own (e.g. from trying the app first).
		boolean withExamples = request.sampleData() == null || request.sampleData();
		user.setSampleData(withExamples);
		try {
			user = this.users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("An account with this email already exists. Sign in instead.");
		}
		if (withExamples) {
			this.sampleData.seed(user.getId(), LocalDate.now());
		}
		this.accounts.sendVerification(user.getId());
		return user;
	}

	@Transactional(readOnly = true)
	public AppUser get(UUID userId) {
		return this.users.findById(userId).orElseThrow(() -> new NotFoundException("Account"));
	}

	/** Deletes every entry and contact in the account, leaving a blank diary. */
	@Transactional
	public AppUser clearAllData(UUID userId) {
		AppUser user = get(userId);
		this.sampleData.clear(userId);
		user.setSampleData(false);
		return user;
	}

}
