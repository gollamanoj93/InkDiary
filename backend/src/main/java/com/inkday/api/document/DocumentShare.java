package com.inkday.api.document;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A link that lets anyone holding it download one document until it expires or is revoked.
 * Only the SHA-256 hash of the link's random token is stored, so the database alone can't be
 * used to rebuild working links.
 */
@Entity
@Table(name = "document_shares")
public class DocumentShare {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID documentId;

	@Column(nullable = false, updatable = false)
	private UUID ownerId;

	@Column(nullable = false, updatable = false, unique = true)
	private String tokenHash;

	@Column(nullable = false, updatable = false)
	private Instant expiresAt;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected DocumentShare() {
	}

	DocumentShare(UUID documentId, UUID ownerId, String tokenHash, Instant expiresAt) {
		this.documentId = documentId;
		this.ownerId = ownerId;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getDocumentId() {
		return this.documentId;
	}

	public Instant getExpiresAt() {
		return this.expiresAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
