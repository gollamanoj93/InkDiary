package com.inkday.api.common;

/** Small helpers for normalising text input before it is stored. */
public final class Text {

	/** Matches a value with at least one non-whitespace character; use on optional fields that must not be blank when sent. */
	public static final String NOT_BLANK_PATTERN = "(?s).*\\S.*";

	private Text() {
	}

	/** Trims the value; blank or null becomes null. */
	public static String clean(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.strip();
		return trimmed.isEmpty() ? null : trimmed;
	}

	public static String orEmpty(String value) {
		return value == null ? "" : value;
	}

}
