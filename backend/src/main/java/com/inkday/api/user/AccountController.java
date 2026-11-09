package com.inkday.api.user;

import java.time.LocalDate;

import com.inkday.api.user.AuthDtos.DeleteAccountRequest;
import com.inkday.api.user.AuthDtos.PasswordResetConfirm;
import com.inkday.api.user.AuthDtos.PasswordResetRequest;
import com.inkday.api.user.AuthDtos.VerifyEmailRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * Account self-service.
 * <ul>
 * <li>Without signing in: ask for a password reset link, set a new password from it, confirm an email address.</li>
 * <li>Signed in: resend the confirmation email, export everything, delete the account.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api")
class AccountController {

	private final AccountService accounts;

	private final AccountExport export;

	AccountController(AccountService accounts, AccountExport export) {
		this.accounts = accounts;
		this.export = export;
	}

	/** Always 202, whether or not the address has an account. */
	@PostMapping("/auth/password-reset")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void requestPasswordReset(@Valid @RequestBody PasswordResetRequest body) {
		this.accounts.requestPasswordReset(body.email());
	}

	@PostMapping("/auth/password-reset/confirm")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void resetPassword(@Valid @RequestBody PasswordResetConfirm body) {
		this.accounts.resetPassword(body.token(), body.newPassword());
	}

	@PostMapping("/auth/verify-email")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void verifyEmail(@Valid @RequestBody VerifyEmailRequest body) {
		this.accounts.verifyEmail(body.token());
	}

	@PostMapping("/account/verify-email/resend")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void resendVerification(@AuthenticationPrincipal AppUserPrincipal me) {
		this.accounts.sendVerification(me.id());
	}

	/** A ZIP of everything in the account (details as JSON, plus each document's file). */
	@GetMapping("/account/export")
	ResponseEntity<StreamingResponseBody> exportData(@AuthenticationPrincipal AppUserPrincipal me) {
		String name = "inkfold-export-" + LocalDate.now() + ".zip";
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType("application/zip"))
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.body(out -> this.export.write(me.id(), out));
	}

	/** Deletes the account and everything in it, then signs this browser out. Needs the password. */
	@PostMapping("/account/delete")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteAccount(@AuthenticationPrincipal AppUserPrincipal me, @Valid @RequestBody DeleteAccountRequest body,
			HttpServletRequest request) {
		this.accounts.deleteAccount(me.id(), body.password());
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		SecurityContextHolder.clearContext();
	}

}
