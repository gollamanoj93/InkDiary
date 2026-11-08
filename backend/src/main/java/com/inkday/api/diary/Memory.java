package com.inkday.api.diary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "memories")
public class Memory {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID ownerId;

	@Column(nullable = false)
	private LocalDate entryDate;

	@Column(nullable = false)
	private String body;

	@Column(nullable = false)
	private String mood;

	@Column(nullable = false)
	private boolean pinned;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected Memory() {
	}

	public Memory(UUID ownerId, LocalDate entryDate, String body, String mood) {
		this.ownerId = ownerId;
		this.entryDate = entryDate;
		this.body = body;
		this.mood = mood;
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public LocalDate getEntryDate() {
		return this.entryDate;
	}

	public String getBody() {
		return this.body;
	}

	public void setBody(String body) {
		this.body = body;
	}

	public String getMood() {
		return this.mood;
	}

	public void setMood(String mood) {
		this.mood = mood;
	}

	public boolean isPinned() {
		return this.pinned;
	}

	public void setPinned(boolean pinned) {
		this.pinned = pinned;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
