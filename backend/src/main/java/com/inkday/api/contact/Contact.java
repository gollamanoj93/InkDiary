package com.inkday.api.contact;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A person in the contact list, linked to the diary date they were added from. */
@Entity
@Table(name = "contacts")
public class Contact {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID ownerId;

	@Column(nullable = false)
	private LocalDate linkedDate;

	@Column(nullable = false)
	private String name;

	private String company;

	private String jobTitle;

	private String tags;

	@Column(nullable = false)
	private String purpose;

	private String howMet;

	private String referredBy;

	private LocalDate followUp;

	private String phone;

	private String email;

	private String address;

	private String notes;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@Column(nullable = false)
	private Instant updatedAt;

	protected Contact() {
	}

	Contact(UUID ownerId) {
		this.ownerId = ownerId;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	void apply(ContactDtos.ContactRequest request) {
		this.linkedDate = request.linkedDate();
		this.name = request.name();
		this.company = request.company();
		this.jobTitle = request.role();
		this.tags = request.tags();
		this.purpose = request.purpose();
		this.howMet = request.howMet();
		this.referredBy = request.reference();
		this.followUp = request.followUp();
		this.phone = request.phone();
		this.email = request.email();
		this.address = request.address();
		this.notes = request.notes();
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public LocalDate getLinkedDate() {
		return this.linkedDate;
	}

	public String getName() {
		return this.name;
	}

	public String getCompany() {
		return this.company;
	}

	public String getJobTitle() {
		return this.jobTitle;
	}

	public String getTags() {
		return this.tags;
	}

	public String getPurpose() {
		return this.purpose;
	}

	public String getHowMet() {
		return this.howMet;
	}

	public String getReferredBy() {
		return this.referredBy;
	}

	public LocalDate getFollowUp() {
		return this.followUp;
	}

	public String getPhone() {
		return this.phone;
	}

	public String getEmail() {
		return this.email;
	}

	public String getAddress() {
		return this.address;
	}

	public String getNotes() {
		return this.notes;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
