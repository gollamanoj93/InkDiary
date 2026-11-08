package com.inkday.api.document;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * File types a scan can be saved as. The server checks each upload's leading bytes against the
 * declared type, so a file can't pretend to be something else.
 */
public enum DocumentFormat {

	PDF("pdf", "application/pdf", ".pdf", new byte[] { '%', 'P', 'D', 'F', '-' }),
	JPEG("jpeg", "image/jpeg", ".jpg", new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF }),
	PNG("png", "image/png", ".png", new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' });

	private final String value;

	private final String contentType;

	private final String extension;

	private final byte[] signature;

	DocumentFormat(String value, String contentType, String extension, byte[] signature) {
		this.value = value;
		this.contentType = contentType;
		this.extension = extension;
		this.signature = signature;
	}

	@JsonValue
	public String value() {
		return this.value;
	}

	public String contentType() {
		return this.contentType;
	}

	public String extension() {
		return this.extension;
	}

	public boolean isImage() {
		return this != PDF;
	}

	/** Whether the bytes start with this format's file signature. */
	public boolean matches(byte[] bytes) {
		if (bytes.length < this.signature.length) {
			return false;
		}
		for (int i = 0; i < this.signature.length; i++) {
			if (bytes[i] != this.signature[i]) {
				return false;
			}
		}
		return true;
	}

	@JsonCreator
	public static DocumentFormat fromValue(String value) {
		return Arrays.stream(values())
			.filter(format -> format.value.equals(value))
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("Unknown document format: " + value));
	}

	@Converter
	static class DbConverter implements AttributeConverter<DocumentFormat, String> {

		@Override
		public String convertToDatabaseColumn(DocumentFormat format) {
			return format == null ? null : format.value;
		}

		@Override
		public DocumentFormat convertToEntityAttribute(String value) {
			return value == null ? null : fromValue(value);
		}

	}

}
