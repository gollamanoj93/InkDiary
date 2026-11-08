package com.inkday.api.document;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.inkday.api.common.Text;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class DocumentDtos {

	private DocumentDtos() {
	}

	/** The JSON "metadata" part of an upload. */
	public record UploadMetadata(
			@NotBlank @Size(max = 160) String title,
			@NotNull DocumentFormat format,
			@Min(1) @Max(200) int pageCount,
			LocalDate linkedDate,
			@Size(max = 2000) String notes) {
	}

	/** Replaces a document's details. Send {@code linkedDate: null} to unlink it from its date. */
	public record DocumentUpdateRequest(
			@NotBlank @Size(max = 160) String title,
			LocalDate linkedDate,
			@Size(max = 2000) String notes) {
	}

	public record DocumentResponse(UUID id, String title, DocumentFormat format, String contentType, long sizeBytes,
			int pageCount, LocalDate linkedDate, String notes, boolean hasThumbnail, Instant createdAt,
			Instant updatedAt) {

		static DocumentResponse from(ScannedDocument d) {
			return new DocumentResponse(d.getId(), d.getTitle(), d.getFormat(), d.getFormat().contentType(),
					d.getSizeBytes(), d.getPageCount(), d.getLinkedDate(), Text.orEmpty(d.getNotes()), d.hasThumbnail(),
					d.getCreatedAt(), d.getUpdatedAt());
		}
	}

	/** How long a share link works. Serialised as "1h", "1d" or "7d". */
	public enum ShareDuration {

		ONE_HOUR("1h", Duration.ofHours(1)), ONE_DAY("1d", Duration.ofDays(1)), SEVEN_DAYS("7d", Duration.ofDays(7));

		private final String value;

		private final Duration duration;

		ShareDuration(String value, Duration duration) {
			this.value = value;
			this.duration = duration;
		}

		@JsonValue
		public String value() {
			return this.value;
		}

		Duration duration() {
			return this.duration;
		}

		@JsonCreator
		public static ShareDuration fromValue(String value) {
			return Arrays.stream(values())
				.filter(d -> d.value.equals(value))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown share duration: " + value));
		}
	}

	public record CreateShareRequest(@NotNull ShareDuration expiresIn) {
	}

	/** {@code url} is only returned when the link is created; the server can't show it again. */
	public record ShareResponse(UUID id, Instant expiresAt, Instant createdAt, String url) {

		static ShareResponse from(DocumentShare share, String url) {
			return new ShareResponse(share.getId(), share.getExpiresAt(), share.getCreatedAt(), url);
		}
	}

}
