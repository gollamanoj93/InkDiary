package com.inkday.api.user;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response bodies for /api/auth and /api/account. */
public final class AuthDtos {

	private AuthDtos() {
	}

	public record RegisterRequest(
			@NotBlank @Email @Size(max = 254) String email,
			@NotBlank @Size(min = 12, max = 72, message = "must be between 12 and 72 characters") String password,
			@NotBlank @Size(max = 80) String displayName,
			/** Add example entries to the new account. Defaults to true. */
			Boolean sampleData) {

		@Override
		public String toString() {
			return "RegisterRequest[email=" + this.email + "]";
		}
	}

	public record LoginRequest(
			@NotBlank @Size(max = 254) String email,
			@NotBlank @Size(max = 72) String password) {

		@Override
		public String toString() {
			return "LoginRequest[email=" + this.email + "]";
		}
	}

	public record UserResponse(UUID id, String email, String displayName, boolean sampleData, boolean emailVerified) {

		static UserResponse from(AppUser user) {
			return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.hasSampleData(),
					user.isEmailVerified());
		}
	}

	public record PasswordResetRequest(@NotBlank @Email @Size(max = 254) String email) {
	}

	public record PasswordResetConfirm(
			@NotBlank @Size(max = 64) String token,
			@NotBlank @Size(min = 12, max = 72, message = "must be between 12 and 72 characters") String newPassword) {

		@Override
		public String toString() {
			return "PasswordResetConfirm[]";
		}
	}

	public record VerifyEmailRequest(@NotBlank @Size(max = 64) String token) {
	}

	public record DeleteAccountRequest(@NotBlank @Size(max = 72) String password) {

		@Override
		public String toString() {
			return "DeleteAccountRequest[]";
		}
	}

}
