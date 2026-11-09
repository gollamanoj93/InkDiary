package com.inkday.api.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "app_users")
public class AppUser {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, unique = true)
	private String email;

	@Column(nullable = false)
	private String passwordHash;

	@Column(nullable = false)
	private String displayName;

	/** True while the example entries created at sign-up are still in place. */
	@Column(nullable = false)
	private boolean sampleData;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	/** When the person proved they own the email address (verification link or password reset). */
	private Instant emailVerifiedAt;

	protected AppUser() {
	}

	public AppUser(String email, String passwordHash, String displayName) {
		this.email = email;
		this.passwordHash = passwordHash;
		this.displayName = displayName;
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public String getEmail() {
		return this.email;
	}

	public String getPasswordHash() {
		return this.passwordHash;
	}

	public String getDisplayName() {
		return this.displayName;
	}

	public boolean hasSampleData() {
		return this.sampleData;
	}

	public void setSampleData(boolean sampleData) {
		this.sampleData = sampleData;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public boolean isEmailVerified() {
		return this.emailVerifiedAt != null;
	}

	public void markEmailVerified() {
		if (this.emailVerifiedAt == null) {
			this.emailVerifiedAt = Instant.now();
		}
	}

	public void changePasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

}
