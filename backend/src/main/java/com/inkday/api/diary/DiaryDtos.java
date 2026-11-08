package com.inkday.api.diary;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.inkday.api.common.Text;
import com.inkday.api.common.TimeOfDay;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request and response bodies for the diary endpoints. */
public final class DiaryDtos {

	private DiaryDtos() {
	}

	// --- To-dos ---

	public record ReminderBody(
			@NotNull @Pattern(regexp = TimeOfDay.PATTERN, message = TimeOfDay.MESSAGE) String time,
			@NotNull RepeatRule repeat) {
	}

	public record AlertBody(
			@NotNull LocalDate date,
			@NotNull @Pattern(regexp = TimeOfDay.PATTERN, message = TimeOfDay.MESSAGE) String time,
			@NotNull AlertLead before) {
	}

	public record CreateTodoRequest(@NotBlank @Size(max = 500) String text) {
	}

	/** Only the fields that are present are changed. */
	public record UpdateTodoRequest(
			@Size(max = 500) @Pattern(regexp = Text.NOT_BLANK_PATTERN, message = "must not be blank") String text,
			Boolean done) {
	}

	public record TodoResponse(UUID id, LocalDate entryDate, String text, boolean done, ReminderBody reminder,
			AlertBody alert) {

		static TodoResponse from(Todo todo) {
			ReminderBody reminder = todo.hasReminder()
					? new ReminderBody(TimeOfDay.format(todo.getReminderTime()), todo.getReminderRepeat()) : null;
			AlertBody alert = todo.hasAlert()
					? new AlertBody(todo.getAlertDate(), TimeOfDay.format(todo.getAlertTime()), todo.getAlertLead()) : null;
			return new TodoResponse(todo.getId(), todo.getEntryDate(), todo.getTitle(), todo.isDone(), reminder, alert);
		}
	}

	// --- Activities ---

	public record ActivityRequest(
			@NotNull @Pattern(regexp = TimeOfDay.PATTERN, message = TimeOfDay.MESSAGE) String time,
			@NotBlank @Size(max = 500) String text,
			@NotBlank @Size(max = 40) String category) {
	}

	public record ActivityResponse(UUID id, LocalDate entryDate, String time, String text, String category) {

		static ActivityResponse from(Activity activity) {
			return new ActivityResponse(activity.getId(), activity.getEntryDate(),
					TimeOfDay.format(activity.getActivityTime()), activity.getDescription(), activity.getCategory());
		}
	}

	// --- Memories ---

	public record CreateMemoryRequest(@NotBlank @Size(max = 4000) String text, @NotBlank @Size(max = 40) String mood) {
	}

	/** Only the fields that are present are changed. */
	public record UpdateMemoryRequest(
			@Size(max = 4000) @Pattern(regexp = Text.NOT_BLANK_PATTERN, message = "must not be blank") String text,
			@Size(max = 40) @Pattern(regexp = Text.NOT_BLANK_PATTERN, message = "must not be blank") String mood,
			Boolean pinned) {
	}

	public record MemoryResponse(UUID id, LocalDate entryDate, String text, String mood, boolean pinned) {

		static MemoryResponse from(Memory memory) {
			return new MemoryResponse(memory.getId(), memory.getEntryDate(), memory.getBody(), memory.getMood(),
					memory.isPinned());
		}
	}

	// --- Pages and ranges ---

	public record DiaryEntryResponse(List<TodoResponse> todos, List<ActivityResponse> activities,
			List<MemoryResponse> memories) {
	}

	/**
	 * Everything the calendar needs for a date range: each date's entry (dates with nothing are left
	 * out), to-dos whose calendar alert lands in the range, and repeating reminders that started on or
	 * before the range ends.
	 */
	public record DiaryRangeResponse(LocalDate from, LocalDate to, Map<String, DiaryEntryResponse> entries,
			List<TodoResponse> alerts, List<TodoResponse> repeatingReminders) {
	}

	/** Reminders and calendar alerts that should notify the user on one day. */
	public record DueResponse(LocalDate date, List<TodoResponse> reminders, List<TodoResponse> alerts) {
	}

}
