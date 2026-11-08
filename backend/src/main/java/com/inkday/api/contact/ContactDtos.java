package com.inkday.api.contact;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.inkday.api.common.Text;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ContactDtos {

	private ContactDtos() {
	}

	/** Used to create and to replace a contact. Optional text fields may be empty. */
	public record ContactRequest(
			@NotNull LocalDate linkedDate,
			@NotBlank @Size(max = 120) String name,
			@Size(max = 120) String company,
			@Size(max = 120) String role,
			@Size(max = 200) String tags,
			@NotBlank @Size(max = 200) String purpose,
			@Size(max = 40) String howMet,
			@Size(max = 120) String reference,
			LocalDate followUp,
			@Size(max = 30) @Pattern(regexp = "^[0-9+()\\-.\\s]*$", message = "may only contain digits, spaces and + ( ) - .") String phone,
			@Email @Size(max = 254) String email,
			@Size(max = 500) String address,
			@Size(max = 4000) String notes) {

		/** Trims every text field; empty optional fields become null. */
		ContactRequest normalized() {
			return new ContactRequest(this.linkedDate, Text.clean(this.name), Text.clean(this.company),
					Text.clean(this.role), Text.clean(this.tags), Text.clean(this.purpose), Text.clean(this.howMet),
					Text.clean(this.reference), this.followUp, Text.clean(this.phone), Text.clean(this.email),
					Text.clean(this.address), Text.clean(this.notes));
		}
	}

	/** Missing optional text comes back as "" so the app can bind it straight into form fields. */
	public record ContactResponse(UUID id, LocalDate linkedDate, String name, String company, String role,
			String tags, String purpose, String howMet, String reference, LocalDate followUp, String phone,
			String email, String address, String notes, Instant createdAt) {

		static ContactResponse from(Contact c) {
			return new ContactResponse(c.getId(), c.getLinkedDate(), c.getName(), Text.orEmpty(c.getCompany()),
					Text.orEmpty(c.getJobTitle()), Text.orEmpty(c.getTags()), c.getPurpose(),
					Text.orEmpty(c.getHowMet()), Text.orEmpty(c.getReferredBy()), c.getFollowUp(),
					Text.orEmpty(c.getPhone()), Text.orEmpty(c.getEmail()), Text.orEmpty(c.getAddress()),
					Text.orEmpty(c.getNotes()), c.getCreatedAt());
		}
	}

}
