package com.inkday.api.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One phone (or other token client) signed in to an account. Holds hashes of its current tokens. */
@Entity
@Table(name = "device_sessions")
public class DeviceSession {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID userId;

	private String deviceName;

	@Column(nullable = false, unique = true)
	private String accessHash;

	@Column(nullable = false)
	private Instant accessExpiresAt;

	@Column(nullable = false, unique = true)
	private String refreshHash;

	private String previousRefreshHash;

	@Column(nullable = false)
	private Instant refreshExpiresAt;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@Column(nullable = false)
	private Instant lastUsedAt;

	protected DeviceSession() {
	}

	DeviceSession(UUID userId, String deviceName) {
		this.userId = userId;
		this.deviceName = deviceName;
		this.createdAt = Instant.now();
		this.lastUsedAt = this.createdAt;
	}

	/** Replaces both tokens; the old refresh token is remembered only to detect reuse. */
	void rotate(String accessHash, Instant accessExpiresAt, String refreshHash, Instant refreshExpiresAt) {
		this.previousRefreshHash = this.refreshHash;
		this.accessHash = accessHash;
		this.accessExpiresAt = accessExpiresAt;
		this.refreshHash = refreshHash;
		this.refreshExpiresAt = refreshExpiresAt;
		this.lastUsedAt = Instant.now();
	}

	void touch(Instant now) {
		this.lastUsedAt = now;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getUserId() {
		return this.userId;
	}

	public Instant getAccessExpiresAt() {
		return this.accessExpiresAt;
	}

	public Instant getRefreshExpiresAt() {
		return this.refreshExpiresAt;
	}

	public Instant getLastUsedAt() {
		return this.lastUsedAt;
	}

}
