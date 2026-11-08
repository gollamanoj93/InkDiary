package com.inkday.api.diary;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "activities")
public class Activity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID ownerId;

	@Column(nullable = false)
	private LocalDate entryDate;

	@Column(nullable = false)
	private LocalTime activityTime;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false)
	private String category;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected Activity() {
	}

	public Activity(UUID ownerId, LocalDate entryDate, LocalTime time, String description, String category) {
		this.ownerId = ownerId;
		this.entryDate = entryDate;
		this.createdAt = Instant.now();
		update(time, description, category);
	}

	public void update(LocalTime time, String description, String category) {
		this.activityTime = time;
		this.description = description;
		this.category = category;
	}

	public UUID getId() {
		return this.id;
	}

	public LocalDate getEntryDate() {
		return this.entryDate;
	}

	public LocalTime getActivityTime() {
		return this.activityTime;
	}

	public String getDescription() {
		return this.description;
	}

	public String getCategory() {
		return this.category;
	}

}
