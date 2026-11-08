import { inject, Injectable } from '@angular/core';
import { from, Observable } from 'rxjs';
import { ActivityDto, DiaryEntryDto, DiaryRangeDto, DueDto, MemoryDto } from '../api/api-types';
import type { DiaryBackend } from '../data-source';
import { DateKey, fromKey, toKey } from '../date-utils';
import { ALERT_LEAD_MS, CalendarAlert, Reminder, TodoRef } from '../models';
import { GuestEntry, GuestRepository, GuestState } from './guest-repository';
import { GuestModeError } from './guest-mode-error';

const allTodos = (s: GuestState): TodoRef[] => Object.values(s.entries).flatMap((e) => e.todos);

function entry(s: GuestState, date: DateKey): GuestEntry {
  return (s.entries[date] ??= { todos: [], activities: [], memories: [] });
}

function findTodo(s: GuestState, id: string): TodoRef {
  const todo = allTodos(s).find((t) => t.id === id);
  if (!todo) throw new GuestModeError('That to-do no longer exists.');
  return todo;
}

function removeWhere(s: GuestState, pick: (e: GuestEntry) => { id: string }[], id: string): void {
  for (const e of Object.values(s.entries)) {
    const list = pick(e);
    const i = list.findIndex((item) => item.id === id);
    if (i >= 0) {
      list.splice(i, 1);
      return;
    }
  }
  throw new GuestModeError('That entry no longer exists.');
}

/** When a calendar alert notifies: its date and time minus the lead time. */
function alertNotifiesAt(alert: CalendarAlert): Date {
  const [h, m] = alert.time.split(':').map(Number);
  const at = fromKey(alert.date);
  at.setHours(h, m);
  return new Date(at.getTime() - ALERT_LEAD_MS[alert.before]);
}

function repeatsOn(reminder: Reminder, day: DateKey): boolean {
  const weekday = fromKey(day).getDay();
  return reminder.repeat === 'daily' || (reminder.repeat === 'weekdays' && weekday % 6 !== 0);
}

/** The diary API for people without an account, stored on this device. Mirrors the server's rules. */
@Injectable({ providedIn: 'root' })
export class LocalDiaryApi implements DiaryBackend {
  private readonly repo = inject(GuestRepository);

  range(fromDate: DateKey, to: DateKey): Observable<DiaryRangeDto> {
    return from(this.repo.read().then((s) => {
      const entries: Record<DateKey, DiaryEntryDto> = {};
      for (const [date, e] of Object.entries(s.entries)) {
        if (date < fromDate || date > to || !(e.todos.length || e.activities.length || e.memories.length)) continue;
        entries[date] = { ...e, activities: [...e.activities].sort((a, b) => a.time.localeCompare(b.time)) };
      }
      const todos = allTodos(s);
      return structuredClone({
        from: fromDate,
        to,
        entries,
        alerts: todos.filter((t) => t.alert && t.alert.date >= fromDate && t.alert.date <= to),
        repeatingReminders: todos.filter((t) => t.reminder && t.reminder.repeat !== 'none' && t.entryDate <= to),
      });
    }));
  }

  due(date: DateKey): Observable<DueDto> {
    return from(this.repo.read().then((s) => {
      const todos = allTodos(s).filter((t) => !t.done);
      const reminders = todos
        .filter((t) => t.reminder && (t.entryDate === date || (t.entryDate < date && repeatsOn(t.reminder, date))))
        .sort((a, b) => a.reminder!.time.localeCompare(b.reminder!.time));
      const alerts = todos.filter((t) => t.alert && toKey(alertNotifiesAt(t.alert)) === date);
      return structuredClone({ date, reminders, alerts });
    }));
  }

  addTodo(date: DateKey, text: string): Observable<TodoRef> {
    return from(this.repo.mutate((s) => {
      const todo: TodoRef = { id: crypto.randomUUID(), entryDate: date, text: text.trim(), done: false, reminder: null, alert: null };
      entry(s, date).todos.push(todo);
      return todo;
    }));
  }

  updateTodo(id: string, changes: { text?: string; done?: boolean }): Observable<TodoRef> {
    return from(this.repo.mutate((s) => {
      const todo = findTodo(s, id);
      if (changes.text !== undefined) todo.text = changes.text.trim();
      if (changes.done !== undefined) todo.done = changes.done;
      return todo;
    }));
  }

  setReminder(id: string, reminder: Reminder): Observable<TodoRef> {
    return this.patch(id, (t) => (t.reminder = { ...reminder }));
  }

  clearReminder(id: string): Observable<TodoRef> {
    return this.patch(id, (t) => (t.reminder = null));
  }

  setAlert(id: string, alert: CalendarAlert): Observable<TodoRef> {
    return this.patch(id, (t) => (t.alert = { ...alert }));
  }

  clearAlert(id: string): Observable<TodoRef> {
    return this.patch(id, (t) => (t.alert = null));
  }

  deleteTodo(id: string): Observable<void> {
    return from(this.repo.mutate((s) => removeWhere(s, (e) => e.todos, id)));
  }

  addActivity(date: DateKey, activity: { time: string; text: string; category: string }): Observable<ActivityDto> {
    return from(this.repo.mutate((s) => {
      const saved: ActivityDto = { id: crypto.randomUUID(), entryDate: date, time: activity.time, text: activity.text.trim(), category: activity.category };
      entry(s, date).activities.push(saved);
      return saved;
    }));
  }

  deleteActivity(id: string): Observable<void> {
    return from(this.repo.mutate((s) => removeWhere(s, (e) => e.activities, id)));
  }

  addMemory(date: DateKey, memory: { text: string; mood: string }): Observable<MemoryDto> {
    return from(this.repo.mutate((s) => {
      const saved: MemoryDto = { id: crypto.randomUUID(), entryDate: date, text: memory.text.trim(), mood: memory.mood, pinned: false };
      entry(s, date).memories.unshift(saved);
      return saved;
    }));
  }

  updateMemory(id: string, changes: { text?: string; mood?: string; pinned?: boolean }): Observable<MemoryDto> {
    return from(this.repo.mutate((s) => {
      const memory = Object.values(s.entries).flatMap((e) => e.memories).find((m) => m.id === id);
      if (!memory) throw new GuestModeError('That memory no longer exists.');
      if (changes.text !== undefined) memory.text = changes.text.trim();
      if (changes.mood !== undefined) memory.mood = changes.mood;
      if (changes.pinned !== undefined) memory.pinned = changes.pinned;
      return memory;
    }));
  }

  deleteMemory(id: string): Observable<void> {
    return from(this.repo.mutate((s) => removeWhere(s, (e) => e.memories, id)));
  }

  private patch(id: string, change: (todo: TodoRef) => void): Observable<TodoRef> {
    return from(this.repo.mutate((s) => {
      const todo = findTodo(s, id);
      change(todo);
      return todo;
    }));
  }
}
