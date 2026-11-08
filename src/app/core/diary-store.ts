import { inject, Injectable, signal } from '@angular/core';
import { firstValueFrom, Observable } from 'rxjs';
import { describeError } from './api/api-error';
import { DiaryEntryDto } from './api/api-types';
import { DataSource } from './data-source';
import { DateKey, fromKey, shiftKey } from './date-utils';
import { Activity, CalendarAlert, DiaryEntry, Memory, Reminder, TodoRef } from './models';
import { ToastService } from './toast-service';

const EMPTY_ENTRY: DiaryEntry = { todos: [], activities: [], memories: [] };

const toEntry = (dto: DiaryEntryDto | undefined): DiaryEntry =>
  dto ? { todos: dto.todos, activities: dto.activities, memories: dto.memories } : EMPTY_ENTRY;

/**
 * Diary pages loaded from the API, cached by date. Pages ask for the dates they show with `load()`;
 * changes are sent to the API and applied locally from its response.
 */
@Injectable({ providedIn: 'root' })
export class DiaryStore {
  private readonly source = inject(DataSource);
  private readonly toasts = inject(ToastService);

  private readonly entries = signal<Record<DateKey, DiaryEntry>>({});
  /** To-dos whose calendar alert lands on a loaded date. */
  private readonly alertTodos = signal<TodoRef[]>([]);
  /** Daily and weekday reminders, which also show on later dates. */
  private readonly repeatingTodos = signal<TodoRef[]>([]);
  private pendingLoads = 0;

  readonly loading = signal(false);
  /** Increases after every saved change, so reminders know to refresh. */
  readonly revision = signal(0);
  /** Increases whenever the cache is cleared (sign-in, sign-out), so open pages reload their dates. */
  readonly generation = signal(0);

  /** The server when signed in, otherwise this device. */
  private get api() {
    return this.source.diary();
  }

  entry(date: DateKey): DiaryEntry {
    return this.entries()[date] ?? EMPTY_ENTRY;
  }

  /** To-dos (from any day) whose calendar alert lands on this date. */
  alertsOn(date: DateKey): TodoRef[] {
    return this.alertTodos().filter((t) => t.alert?.date === date);
  }

  /** To-dos whose reminder goes off on this date, including repeating ones from earlier days. */
  remindersOn(date: DateKey): TodoRef[] {
    const weekday = fromKey(date).getDay();
    const own = this.entry(date).todos.filter((t) => t.reminder).map((t) => ({ ...t, entryDate: date }));
    const repeating = this.repeatingTodos().filter(
      (t) =>
        t.entryDate < date &&
        (t.reminder?.repeat === 'daily' || (t.reminder?.repeat === 'weekdays' && weekday % 6 !== 0)),
    );
    return [...own, ...repeating];
  }

  /** Fetches every date from `from` to `to` (at most 62 days) and replaces the cached copies. */
  async load(from: DateKey, to: DateKey): Promise<void> {
    this.pendingLoads++;
    this.loading.set(true);
    try {
      const range = await firstValueFrom(this.api.range(from, to));
      this.entries.update((all) => {
        const next = { ...all };
        for (let d = from; d <= to; d = shiftKey(d, 1)) next[d] = toEntry(range.entries[d]);
        return next;
      });
      this.alertTodos.update((list) => [
        ...list.filter((t) => !t.alert || t.alert.date < from || t.alert.date > to),
        ...range.alerts,
      ]);
      this.repeatingTodos.update((list) => [...list.filter((t) => t.entryDate > to), ...range.repeatingReminders]);
    } catch (error) {
      this.toasts.show(describeError(error), { title: 'Couldn’t load your diary', tone: 'alert' });
    } finally {
      if (--this.pendingLoads === 0) this.loading.set(false);
    }
  }

  /** Forgets everything, e.g. after signing out. */
  reset(): void {
    this.entries.set({});
    this.alertTodos.set([]);
    this.repeatingTodos.set([]);
    this.generation.update((n) => n + 1);
  }

  // --- To-dos ---

  addTodo(date: DateKey, text: string): Promise<boolean> {
    return this.save(this.api.addTodo(date, text), (todo) => this.applyTodo(todo));
  }

  toggleTodo(date: DateKey, id: string): Promise<boolean> {
    const todo = this.entry(date).todos.find((t) => t.id === id);
    if (!todo) return Promise.resolve(false);
    return this.save(this.api.updateTodo(id, { done: !todo.done }), (t) => this.applyTodo(t));
  }

  setReminder(_date: DateKey, id: string, reminder: Reminder | null): Promise<boolean> {
    const request = reminder ? this.api.setReminder(id, reminder) : this.api.clearReminder(id);
    return this.save(request, (t) => this.applyTodo(t));
  }

  setAlert(_date: DateKey, id: string, alert: CalendarAlert | null): Promise<boolean> {
    const request = alert ? this.api.setAlert(id, alert) : this.api.clearAlert(id);
    return this.save(request, (t) => this.applyTodo(t));
  }

  deleteTodo(date: DateKey, id: string): Promise<boolean> {
    return this.save(this.api.deleteTodo(id), () => {
      this.updateEntry(date, (e) => ({ ...e, todos: e.todos.filter((t) => t.id !== id) }));
      this.alertTodos.update((list) => list.filter((t) => t.id !== id));
      this.repeatingTodos.update((list) => list.filter((t) => t.id !== id));
    });
  }

  // --- Activities ---

  addActivity(date: DateKey, activity: Omit<Activity, 'id'>): Promise<boolean> {
    return this.save(this.api.addActivity(date, activity), (a) =>
      this.updateEntry(date, (e) => ({ ...e, activities: [...e.activities, a] })),
    );
  }

  deleteActivity(date: DateKey, id: string): Promise<boolean> {
    return this.save(this.api.deleteActivity(id), () =>
      this.updateEntry(date, (e) => ({ ...e, activities: e.activities.filter((a) => a.id !== id) })),
    );
  }

  // --- Memories ---

  addMemory(date: DateKey, memory: Omit<Memory, 'id' | 'pinned'>): Promise<boolean> {
    return this.save(this.api.addMemory(date, memory), (m) =>
      this.updateEntry(date, (e) => ({ ...e, memories: [m, ...e.memories] })),
    );
  }

  toggleMemoryPin(date: DateKey, id: string): Promise<boolean> {
    const memory = this.entry(date).memories.find((m) => m.id === id);
    if (!memory) return Promise.resolve(false);
    return this.save(this.api.updateMemory(id, { pinned: !memory.pinned }), (saved) =>
      this.updateEntry(date, (e) => ({ ...e, memories: e.memories.map((m) => (m.id === id ? saved : m)) })),
    );
  }

  deleteMemory(date: DateKey, id: string): Promise<boolean> {
    return this.save(this.api.deleteMemory(id), () =>
      this.updateEntry(date, (e) => ({ ...e, memories: e.memories.filter((m) => m.id !== id) })),
    );
  }

  // --- Helpers ---

  /** Sends a change; on success applies the response, otherwise explains the failure. */
  private async save<T>(request: Observable<T>, apply: (value: T) => void): Promise<boolean> {
    try {
      apply(await firstValueFrom(request));
      this.revision.update((n) => n + 1);
      return true;
    } catch (error) {
      this.toasts.show(describeError(error), { title: 'Couldn’t save that change', tone: 'alert' });
      return false;
    }
  }

  private applyTodo(todo: TodoRef): void {
    this.updateEntry(todo.entryDate, (e) => {
      const exists = e.todos.some((t) => t.id === todo.id);
      return { ...e, todos: exists ? e.todos.map((t) => (t.id === todo.id ? todo : t)) : [...e.todos, todo] };
    });
    this.alertTodos.update((list) => [...list.filter((t) => t.id !== todo.id), ...(todo.alert ? [todo] : [])]);
    this.repeatingTodos.update((list) => [
      ...list.filter((t) => t.id !== todo.id),
      ...(todo.reminder && todo.reminder.repeat !== 'none' ? [todo] : []),
    ]);
  }

  private updateEntry(date: DateKey, change: (entry: DiaryEntry) => DiaryEntry): void {
    this.entries.update((all) => ({ ...all, [date]: change(all[date] ?? EMPTY_ENTRY) }));
  }
}
