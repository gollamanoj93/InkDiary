package com.inkday.api.diary;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** How often a to-do's reminder repeats. Serialised as "none", "daily" or "weekdays". */
public enum RepeatRule {

	NONE("none"), DAILY("daily"), WEEKDAYS("weekdays");

	private final String value;

	RepeatRule(String value) {
		this.value = value;
	}

	@JsonValue
	public String value() {
		return this.value;
	}

	@JsonCreator
	public static RepeatRule fromValue(String value) {
		return Arrays.stream(values())
			.filter(rule -> rule.value.equals(value))
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("Unknown repeat rule: " + value));
	}

	/** Whether a reminder set on {@code from} repeats onto the later date {@code day}. */
	boolean repeatsOn(LocalDate day) {
		return switch (this) {
			case NONE -> false;
			case DAILY -> true;
			case WEEKDAYS -> day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY;
		};
	}

	@Converter
	static class DbConverter implements AttributeConverter<RepeatRule, String> {

		@Override
		public String convertToDatabaseColumn(RepeatRule rule) {
			return rule == null ? null : rule.value;
		}

		@Override
		public RepeatRule convertToEntityAttribute(String value) {
			return value == null ? null : fromValue(value);
		}

	}

}
