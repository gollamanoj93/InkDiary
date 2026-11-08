package com.inkday.api.diary;

import java.time.Duration;
import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** How long before a calendar alert's time the user is notified. Serialised as "0", "10m", "1h", "1d" or "1w". */
public enum AlertLead {

	AT_TIME("0", Duration.ZERO),
	TEN_MINUTES("10m", Duration.ofMinutes(10)),
	ONE_HOUR("1h", Duration.ofHours(1)),
	ONE_DAY("1d", Duration.ofDays(1)),
	ONE_WEEK("1w", Duration.ofDays(7));

	/** The longest lead time; alerts further away than this cannot notify today. */
	static final Duration MAX = Duration.ofDays(7);

	private final String value;

	private final Duration duration;

	AlertLead(String value, Duration duration) {
		this.value = value;
		this.duration = duration;
	}

	@JsonValue
	public String value() {
		return this.value;
	}

	public Duration duration() {
		return this.duration;
	}

	@JsonCreator
	public static AlertLead fromValue(String value) {
		return Arrays.stream(values())
			.filter(lead -> lead.value.equals(value))
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("Unknown alert lead time: " + value));
	}

	@Converter
	static class DbConverter implements AttributeConverter<AlertLead, String> {

		@Override
		public String convertToDatabaseColumn(AlertLead lead) {
			return lead == null ? null : lead.value;
		}

		@Override
		public AlertLead convertToEntityAttribute(String value) {
			return value == null ? null : fromValue(value);
		}

	}

}
