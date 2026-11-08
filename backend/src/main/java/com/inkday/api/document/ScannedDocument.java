package com.inkday.api.document;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A scanned document. The file itself lives in {@link DocumentStorage}; this row holds its details. */
@Entity
@Table(name = "documents")
public class ScannedDocument {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID ownerId;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false, updatable = false)
	@Convert(converter = DocumentFormat.DbConverter.class)
	private DocumentFormat format;

	@Column(nullable = false, updatable = false)
	private long sizeBytes;

	@Column(nullable = false, updatable = false)
	private int pageCount;

	@Column(nullable = false, updatable = false)
	private String sha256;

	@Column(nullable = false, updatable = false)
	private boolean hasThumbnail;

	/** The diary date this document is linked to, if any. */
	private LocalDate linkedDate;

	private String notes;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@Column(nullable = false)
	private Instant updatedAt;

	protected ScannedDocument() {
	}

	ScannedDocument(UUID ownerId, DocumentFormat format, long sizeBytes, int pageCount, String sha256,
			boolean hasThumbnail) {
		this.ownerId = ownerId;
		this.format = format;
		this.sizeBytes = sizeBytes;
		this.pageCount = pageCount;
		this.sha256 = sha256;
		this.hasThumbnail = hasThumbnail;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	void describe(String title, LocalDate linkedDate, String notes) {
		this.title = title;
		this.linkedDate = linkedDate;
		this.notes = notes;
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getOwnerId() {
		return this.ownerId;
	}

	public String getTitle() {
		return this.title;
	}

	public DocumentFormat getFormat() {
		return this.format;
	}

	public long getSizeBytes() {
		return this.sizeBytes;
	}

	public int getPageCount() {
		return this.pageCount;
	}

	public boolean hasThumbnail() {
		return this.hasThumbnail;
	}

	public LocalDate getLinkedDate() {
		return this.linkedDate;
	}

	public String getNotes() {
		return this.notes;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

	/** A safe download name built from the title, e.g. "Electricity bill October.pdf". */
	String downloadName() {
		String base = this.title.replaceAll("[^\\p{L}\\p{N} ._()-]", "_").strip();
		if (base.length() > 100) {
			base = base.substring(0, 100).strip();
		}
		return (base.isEmpty() ? "document" : base) + this.format.extension();
	}

}
