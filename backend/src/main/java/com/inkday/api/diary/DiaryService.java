package com.inkday.api.diary;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

import com.inkday.api.common.BadRequestException;
import com.inkday.api.common.NotFoundException;
import com.inkday.api.common.Text;
import com.inkday.api.common.TimeOfDay;
import com.inkday.api.diary.DiaryDtos.ActivityRequest;
import com.inkday.api.diary.DiaryDtos.ActivityResponse;
import com.inkday.api.diary.DiaryDtos.AlertBody;
import com.inkday.api.diary.DiaryDtos.CreateMemoryRequest;
import com.inkday.api.diary.DiaryDtos.DiaryEntryResponse;
import com.inkday.api.diary.DiaryDtos.DiaryRangeResponse;
import com.inkday.api.diary.DiaryDtos.DueResponse;
import com.inkday.api.diary.DiaryDtos.MemoryResponse;
import com.inkday.api.diary.DiaryDtos.ReminderBody;
import com.inkday.api.diary.DiaryDtos.TodoResponse;
import com.inkday.api.diary.DiaryDtos.UpdateMemoryRequest;
import com.inkday.api.diary.DiaryDtos.UpdateTodoRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Diary pages (to-dos, activities and memories) for one owner. Every method is scoped to that owner. */
@Service
@Transactional
public class DiaryService {

	/** Longest range one calendar request may load: a six-week month grid with room to spare. */
	static final int MAX_RANGE_DAYS = 62;

	private final TodoRepository todos;

	private final ActivityRepository activities;

	private final MemoryRepository memories;

	DiaryService(TodoRepository todos, ActivityRepository activities, MemoryRepository memories) {
		this.todos = todos;
		this.activities = activities;
		this.memories = memories;
	}

	// --- Reading ---

	@Transactional(readOnly = true)
	public DiaryRangeResponse range(UUID owner, LocalDate from, LocalDate to) {
		if (to.isBefore(from)) {
			throw new BadRequestException("The end date must be on or after the start date.");
		}
		if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
			throw new BadRequestException("Load at most " + MAX_RANGE_DAYS + " days at a time.");
		}
		Map<LocalDate, List<TodoResponse>> todosByDate = new TreeMap<>();
		Map<LocalDate, List<ActivityResponse>> activitiesByDate = new TreeMap<>();
		Map<LocalDate, List<MemoryResponse>> memoriesByDate = new TreeMap<>();
		this.todos.findByOwnerIdAndEntryDateBetweenOrderByCreatedAtAsc(owner, from, to)
			.forEach(t -> todosByDate.computeIfAbsent(t.getEntryDate(), d -> new ArrayList<>()).add(TodoResponse.from(t)));
		this.activities.findByOwnerIdAndEntryDateBetweenOrderByActivityTimeAsc(owner, from, to)
			.forEach(a -> activitiesByDate.computeIfAbsent(a.getEntryDate(), d -> new ArrayList<>()).add(ActivityResponse.from(a)));
		this.memories.findByOwnerIdAndEntryDateBetweenOrderByCreatedAtDesc(owner, from, to)
			.forEach(m -> memoriesByDate.computeIfAbsent(m.getEntryDate(), d -> new ArrayList<>()).add(MemoryResponse.from(m)));

		Map<String, DiaryEntryResponse> entries = new TreeMap<>();
		Stream.of(todosByDate.keySet(), activitiesByDate.keySet(), memoriesByDate.keySet())
			.flatMap(Set::stream)
			.distinct()
			.forEach(date -> entries.put(date.toString(), new DiaryEntryResponse(
					todosByDate.getOrDefault(date, List.of()),
					activitiesByDate.getOrDefault(date, List.of()),
					memoriesByDate.getOrDefault(date, List.of()))));

		List<TodoResponse> alerts = this.todos
			.findByOwnerIdAndAlertDateBetweenOrderByAlertDateAscAlertTimeAsc(owner, from, to)
			.stream().map(TodoResponse::from).toList();
		List<TodoResponse> repeating = repeatingReminders(owner, to).stream().map(TodoResponse::from).toList();
		return new DiaryRangeResponse(from, to, entries, alerts, repeating);
	}

	/** Reminders and calendar alerts that notify on {@code day}, skipping to-dos already done. */
	@Transactional(readOnly = true)
	public DueResponse due(UUID owner, LocalDate day) {
		List<Todo> reminders = Stream.concat(
				this.todos.findByOwnerIdAndEntryDateBetweenOrderByCreatedAtAsc(owner, day, day).stream(),
				repeatingReminders(owner, day).stream().filter(t -> t.getEntryDate().isBefore(day)))
			.filter(t -> !t.isDone() && t.remindsOn(day))
			.sorted(Comparator.comparing(Todo::getReminderTime))
			.toList();
		// An alert notifies up to a week before its date, so look that far ahead.
		List<Todo> alerts = this.todos
			.findByOwnerIdAndAlertDateBetweenOrderByAlertDateAscAlertTimeAsc(owner, day, day.plusDays(AlertLead.MAX.toDays()))
			.stream()
			.filter(t -> !t.isDone() && t.alertNotifiesAt().toLocalDate().equals(day))
			.toList();
		return new DueResponse(day, reminders.stream().map(TodoResponse::from).toList(),
				alerts.stream().map(TodoResponse::from).toList());
	}

	private List<Todo> repeatingReminders(UUID owner, LocalDate onOrBefore) {
		return this.todos.findByOwnerIdAndReminderRepeatInAndEntryDateLessThanEqual(owner,
				EnumSet.of(RepeatRule.DAILY, RepeatRule.WEEKDAYS), onOrBefore);
	}

	// --- To-dos ---

	public TodoResponse addTodo(UUID owner, LocalDate date, String text) {
		return TodoResponse.from(this.todos.save(new Todo(owner, date, text.strip())));
	}

	public TodoResponse updateTodo(UUID owner, UUID id, UpdateTodoRequest request) {
		Todo todo = todo(owner, id);
		if (request.text() != null) {
			todo.setTitle(request.text().strip());
		}
		if (request.done() != null) {
			todo.setDone(request.done());
		}
		return TodoResponse.from(todo);
	}

	public TodoResponse setReminder(UUID owner, UUID id, ReminderBody reminder) {
		Todo todo = todo(owner, id);
		todo.setReminder(TimeOfDay.parse(reminder.time()), reminder.repeat());
		return TodoResponse.from(todo);
	}

	public TodoResponse clearReminder(UUID owner, UUID id) {
		Todo todo = todo(owner, id);
		todo.setReminder(null, null);
		return TodoResponse.from(todo);
	}

	public TodoResponse setAlert(UUID owner, UUID id, AlertBody alert) {
		Todo todo = todo(owner, id);
		todo.setAlert(alert.date(), TimeOfDay.parse(alert.time()), alert.before());
		return TodoResponse.from(todo);
	}

	public TodoResponse clearAlert(UUID owner, UUID id) {
		Todo todo = todo(owner, id);
		todo.setAlert(null, null, null);
		return TodoResponse.from(todo);
	}

	public void deleteTodo(UUID owner, UUID id) {
		this.todos.delete(todo(owner, id));
	}

	@Transactional(readOnly = true)
	public TodoResponse getTodo(UUID owner, UUID id) {
		return TodoResponse.from(todo(owner, id));
	}

	private Todo todo(UUID owner, UUID id) {
		return this.todos.findByIdAndOwnerId(id, owner).orElseThrow(() -> new NotFoundException("To-do"));
	}

	// --- Activities ---

	public ActivityResponse addActivity(UUID owner, LocalDate date, ActivityRequest request) {
		Activity activity = new Activity(owner, date, TimeOfDay.parse(request.time()), request.text().strip(),
				request.category().strip());
		return ActivityResponse.from(this.activities.save(activity));
	}

	public ActivityResponse updateActivity(UUID owner, UUID id, ActivityRequest request) {
		Activity activity = activity(owner, id);
		activity.update(TimeOfDay.parse(request.time()), request.text().strip(), request.category().strip());
		return ActivityResponse.from(activity);
	}

	public void deleteActivity(UUID owner, UUID id) {
		this.activities.delete(activity(owner, id));
	}

	private Activity activity(UUID owner, UUID id) {
		return this.activities.findByIdAndOwnerId(id, owner).orElseThrow(() -> new NotFoundException("Activity"));
	}

	// --- Memories ---

	public MemoryResponse addMemory(UUID owner, LocalDate date, CreateMemoryRequest request) {
		return MemoryResponse.from(this.memories.save(new Memory(owner, date, request.text().strip(), request.mood().strip())));
	}

	public MemoryResponse updateMemory(UUID owner, UUID id, UpdateMemoryRequest request) {
		Memory memory = memory(owner, id);
		if (request.text() != null) {
			memory.setBody(Text.clean(request.text()));
		}
		if (request.mood() != null) {
			memory.setMood(Text.clean(request.mood()));
		}
		if (request.pinned() != null) {
			memory.setPinned(request.pinned());
		}
		return MemoryResponse.from(memory);
	}

	public void deleteMemory(UUID owner, UUID id) {
		this.memories.delete(memory(owner, id));
	}

	private Memory memory(UUID owner, UUID id) {
		return this.memories.findByIdAndOwnerId(id, owner).orElseThrow(() -> new NotFoundException("Memory"));
	}

	// --- Whole account ---

	public void deleteAll(UUID owner) {
		this.todos.deleteAllByOwner(owner);
		this.activities.deleteAllByOwner(owner);
		this.memories.deleteAllByOwner(owner);
	}

}
