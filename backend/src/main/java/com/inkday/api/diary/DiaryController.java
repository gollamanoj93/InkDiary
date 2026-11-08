package com.inkday.api.diary;

import java.time.LocalDate;
import java.util.UUID;

import com.inkday.api.diary.DiaryDtos.ActivityRequest;
import com.inkday.api.diary.DiaryDtos.ActivityResponse;
import com.inkday.api.diary.DiaryDtos.AlertBody;
import com.inkday.api.diary.DiaryDtos.CreateMemoryRequest;
import com.inkday.api.diary.DiaryDtos.CreateTodoRequest;
import com.inkday.api.diary.DiaryDtos.DiaryRangeResponse;
import com.inkday.api.diary.DiaryDtos.DueResponse;
import com.inkday.api.diary.DiaryDtos.MemoryResponse;
import com.inkday.api.diary.DiaryDtos.ReminderBody;
import com.inkday.api.diary.DiaryDtos.TodoResponse;
import com.inkday.api.diary.DiaryDtos.UpdateMemoryRequest;
import com.inkday.api.diary.DiaryDtos.UpdateTodoRequest;
import com.inkday.api.user.AppUserPrincipal;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Diary pages and their to-dos, activities and memories. Dates are ISO calendar dates (2026-10-26)
 * in the user's own time zone; times are "HH:mm".
 */
@RestController
@RequestMapping("/api")
class DiaryController {

	private final DiaryService diary;

	DiaryController(DiaryService diary) {
		this.diary = diary;
	}

	// --- Reading ---

	/** Entries, alerts and repeating reminders for a calendar range (at most 62 days). */
	@GetMapping("/diary")
	DiaryRangeResponse range(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam LocalDate from,
			@RequestParam LocalDate to) {
		return this.diary.range(me.id(), from, to);
	}

	/** One diary page. */
	@GetMapping("/diary/{date}")
	DiaryRangeResponse day(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable LocalDate date) {
		return this.diary.range(me.id(), date, date);
	}

	/** Reminders and calendar alerts that go off on a given day. */
	@GetMapping("/reminders/due")
	DueResponse due(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam LocalDate date) {
		return this.diary.due(me.id(), date);
	}

	// --- To-dos ---

	@PostMapping("/diary/{date}/todos")
	@ResponseStatus(HttpStatus.CREATED)
	TodoResponse addTodo(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable LocalDate date,
			@Valid @RequestBody CreateTodoRequest body) {
		return this.diary.addTodo(me.id(), date, body.text());
	}

	@GetMapping("/todos/{id}")
	TodoResponse getTodo(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		return this.diary.getTodo(me.id(), id);
	}

	@PatchMapping("/todos/{id}")
	TodoResponse updateTodo(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody UpdateTodoRequest body) {
		return this.diary.updateTodo(me.id(), id, body);
	}

	@PutMapping("/todos/{id}/reminder")
	TodoResponse setReminder(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody ReminderBody body) {
		return this.diary.setReminder(me.id(), id, body);
	}

	@DeleteMapping("/todos/{id}/reminder")
	TodoResponse clearReminder(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		return this.diary.clearReminder(me.id(), id);
	}

	@PutMapping("/todos/{id}/alert")
	TodoResponse setAlert(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody AlertBody body) {
		return this.diary.setAlert(me.id(), id, body);
	}

	@DeleteMapping("/todos/{id}/alert")
	TodoResponse clearAlert(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		return this.diary.clearAlert(me.id(), id);
	}

	@DeleteMapping("/todos/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteTodo(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		this.diary.deleteTodo(me.id(), id);
	}

	// --- Activities ---

	@PostMapping("/diary/{date}/activities")
	@ResponseStatus(HttpStatus.CREATED)
	ActivityResponse addActivity(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable LocalDate date,
			@Valid @RequestBody ActivityRequest body) {
		return this.diary.addActivity(me.id(), date, body);
	}

	@PutMapping("/activities/{id}")
	ActivityResponse updateActivity(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody ActivityRequest body) {
		return this.diary.updateActivity(me.id(), id, body);
	}

	@DeleteMapping("/activities/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteActivity(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		this.diary.deleteActivity(me.id(), id);
	}

	// --- Memories ---

	@PostMapping("/diary/{date}/memories")
	@ResponseStatus(HttpStatus.CREATED)
	MemoryResponse addMemory(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable LocalDate date,
			@Valid @RequestBody CreateMemoryRequest body) {
		return this.diary.addMemory(me.id(), date, body);
	}

	@PatchMapping("/memories/{id}")
	MemoryResponse updateMemory(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody UpdateMemoryRequest body) {
		return this.diary.updateMemory(me.id(), id, body);
	}

	@DeleteMapping("/memories/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteMemory(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		this.diary.deleteMemory(me.id(), id);
	}

}
