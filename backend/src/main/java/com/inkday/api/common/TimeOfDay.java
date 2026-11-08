package com.inkday.api.common;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Times of day travel over the API as 24-hour "HH:mm" strings, e.g. "09:30". */
public final class TimeOfDay {

	public static final String PATTERN = "^([01]\\d|2[0-3]):[0-5]\\d$";

	public static final String MESSAGE = "must be a 24-hour time like 09:30";

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("HH:mm");

	private TimeOfDay() {
	}

	public static LocalTime parse(String value) {
		return LocalTime.parse(value, FORMAT);
	}

	public static String format(LocalTime time) {
		return time == null ? null : time.format(FORMAT);
	}

}
